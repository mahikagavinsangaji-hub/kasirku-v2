<?php
/**
 * Kasir KU API v2 — Endpoint Baru (Menu Pesanan Terpadu, QR Meja, QRIS/Transfer Toko,
 * Reservasi, Varian Produk, Notifikasi Pop-Up FCM, Feature Flags, Audit Logs & Play Release Info).
 *
 * CATATAN: Seluruh endpoint lama v1 (/auth/*, /sync/*, /storage/upload, /health) tetap utuh.
 * Pembayaran QRIS / Transfer Bank di endpoint ini HANYA untuk transaksi fisik barang/jasa/reservasi toko.
 */

declare(strict_types=1);

function kasirku_v2_create_order(
    PDO $pdo,
    array $config,
    string $storeId,
    string $source,
    array $body,
    string $actorUserId = '',
    string $actorRole = 'GUEST'
): array {
    $serviceMode = strtoupper(trim((string)($body['service_mode'] ?? 'TAKE_AWAY')));
    if (!in_array($serviceMode, ['DINE_IN', 'TAKE_AWAY'], true)) {
        $serviceMode = 'TAKE_AWAY';
    }
    $tableCode = strtoupper(trim((string)($body['table_code'] ?? '')));
    $customerName = substr(trim((string)($body['customer_name'] ?? '')), 0, 150);
    $customerNote = substr(trim((string)($body['customer_note'] ?? '')), 0, 1000);
    $rawWa = trim((string)($body['customer_whatsapp'] ?? ''));
    $customerWa = $rawWa !== '' ? kasirku_normalize_phone_628($rawWa) : '';

    if ($source !== 'POS_CASHIER' && $customerName === '') {
        kasirku_error('Nama pelanggan wajib diisi.', 422, 'MISSING_CUSTOMER_NAME');
    }
    if ($source !== 'POS_CASHIER' && $rawWa === '') {
        kasirku_error('Nomor WhatsApp pelanggan wajib diisi.', 422, 'MISSING_WHATSAPP');
    }
    if ($rawWa !== '' && $customerWa === '') {
        kasirku_error('Format nomor WhatsApp tidak valid (gunakan 08... atau 628...).', 422, 'INVALID_WHATSAPP');
    }

    $paymentMethod = strtoupper(trim((string)($body['payment_method'] ?? 'TUNAI')));
    if (!in_array($paymentMethod, ['TUNAI', 'QRIS', 'BANK_TRANSFER'], true)) {
        kasirku_error('Metode pembayaran tidak didukung. Pilih TUNAI, QRIS, atau BANK_TRANSFER.', 422, 'INVALID_PAYMENT_METHOD');
    }
    $paymentMethodId = substr(trim((string)($body['payment_method_id'] ?? '')), 0, 64);

    if ($paymentMethod === 'QRIS' && !kasirku_v2_flag_enabled($pdo, $storeId, 'qris_enabled', true)) {
        kasirku_error('Pembayaran QRIS toko sedang dinonaktifkan sementara.', 403, 'FEATURE_DISABLED');
    }
    if ($paymentMethod === 'BANK_TRANSFER' && !kasirku_v2_flag_enabled($pdo, $storeId, 'bank_transfer_enabled', true)) {
        kasirku_error('Pembayaran Transfer Bank toko sedang dinonaktifkan sementara.', 403, 'FEATURE_DISABLED');
    }

    $rawItems = $body['items'] ?? null;
    if (!is_array($rawItems) || count($rawItems) === 0) {
        kasirku_error('Minimal 1 item pesanan wajib disertakan.', 422, 'EMPTY_ITEMS');
    }
    if (count($rawItems) > 100) {
        kasirku_error('Jumlah jenis item per pesanan maksimal 100.', 422, 'TOO_MANY_ITEMS');
    }

    $nowMs = kasirku_now_ms();
    $queueDate = date('Y-m-d');
    $orderId = kasirku_v2_uuid('ord');
    $trackingToken = bin2hex(random_bytes(16));
    $trackingHash = hash('sha256', $trackingToken);

    $pdo->beginTransaction();
    try {
        // 1. Hitung ulang harga, diskon, biaya layanan, pajak, dan cek stok langsung dari DB server
        $prodStmt = $pdo->prepare(
            'SELECT id, nama_produk, harga_jual, stok FROM products WHERE store_id = ? AND id = ? LIMIT 1 FOR UPDATE'
        );
        $varStmt = $pdo->prepare(
            'SELECT id, variant_name, attributes_json, harga_jual, stok, is_unlimited, is_active FROM product_variants WHERE store_id = ? AND id = ? AND product_id = ? LIMIT 1 FOR UPDATE'
        );

        $computedItems = [];
        $decrementedAddons = [];
        $subtotal = 0;

        foreach ($rawItems as $rawItem) {
            if (!is_array($rawItem)) {
                continue;
            }
            $productId = trim((string)($rawItem['product_id'] ?? ''));
            $variantId = trim((string)($rawItem['variant_id'] ?? ''));
            $rawAddons = is_array($rawItem['addon_variant_ids'] ?? null) ? $rawItem['addon_variant_ids'] : [];
            $qty = max(1, min(999, (int)($rawItem['qty'] ?? 1)));
            $itemNote = substr(trim((string)($rawItem['item_note'] ?? '')), 0, 255);

            if ($productId === '') {
                $pdo->rollBack();
                kasirku_error('ID produk pada item pesanan tidak valid.', 422, 'INVALID_PRODUCT_ID');
            }

            $prodStmt->execute([$storeId, $productId]);
            $prod = $prodStmt->fetch(PDO::FETCH_ASSOC);
            if (!$prod) {
                $pdo->rollBack();
                kasirku_error('Produk tidak ditemukan di katalog toko.', 404, 'PRODUCT_NOT_FOUND');
            }

            $baseProdPrice = (int)$prod['harga_jual'];
            $unitPrice = $baseProdPrice;
            $itemName = (string)$prod['nama_produk'];
            $variantLabels = [];

            if ($variantId !== '') {
                $varStmt->execute([$storeId, $variantId, $productId]);
                $variant = $varStmt->fetch(PDO::FETCH_ASSOC);
                if (!$variant || ((int)$variant['is_active']) !== 1) {
                    $pdo->rollBack();
                    kasirku_error('Varian produk tidak ditemukan atau nonaktif.', 404, 'VARIANT_NOT_FOUND');
                }
                $unitPrice = (int)$variant['harga_jual'];
                $primaryLabel = (string)$variant['variant_name'];
                $variantLabels[] = $primaryLabel;
                $isUnlimited = ((int)$variant['is_unlimited']) === 1;
                if (!$isUnlimited) {
                    $avail = (int)$variant['stok'];
                    if ($avail < $qty) {
                        $pdo->rollBack();
                        kasirku_error("Stok varian '{$itemName} - {$primaryLabel}' tidak mencukupi (sisa {$avail}).", 409, 'OUT_OF_STOCK');
                    }
                    $dec = $pdo->prepare('UPDATE product_variants SET stok = stok - ?, updated_at_ms = ? WHERE store_id = ? AND id = ?');
                    $dec->execute([$qty, $nowMs, $storeId, $variantId]);
                }

                // Multi-grup varian / topping tambahan (maks 20 opsi unik per item)
                $seenAddons = [$variantId => true];
                $addonCount = 0;
                foreach ($rawAddons as $rawAddonId) {
                    if ($addonCount >= 20) {
                        break;
                    }
                    $addonId = trim((string)$rawAddonId);
                    if ($addonId === '' || isset($seenAddons[$addonId])) {
                        continue;
                    }
                    $seenAddons[$addonId] = true;
                    $varStmt->execute([$storeId, $addonId, $productId]);
                    $addonVar = $varStmt->fetch(PDO::FETCH_ASSOC);
                    if (!$addonVar || ((int)$addonVar['is_active']) !== 1) {
                        $pdo->rollBack();
                        kasirku_error('Salah satu varian/topping tambahan tidak ditemukan atau nonaktif.', 404, 'VARIANT_NOT_FOUND');
                    }
                    $addonLabel = (string)$addonVar['variant_name'];
                    $attrs = json_decode((string)($addonVar['attributes_json'] ?? '{}'), true);
                    if (is_array($attrs) && isset($attrs['extra_price']) && is_numeric($attrs['extra_price'])) {
                        $extraDelta = max(0, (int)$attrs['extra_price']);
                    } else {
                        $extraDelta = max(0, ((int)$addonVar['harga_jual']) - $baseProdPrice);
                    }
                    $unitPrice += $extraDelta;
                    $variantLabels[] = $addonLabel;
                    if (((int)$addonVar['is_unlimited']) !== 1) {
                        $avail = (int)$addonVar['stok'];
                        if ($avail < $qty) {
                            $pdo->rollBack();
                            kasirku_error("Stok varian '{$itemName} - {$addonLabel}' tidak mencukupi (sisa {$avail}).", 409, 'OUT_OF_STOCK');
                        }
                        $dec = $pdo->prepare('UPDATE product_variants SET stok = stok - ?, updated_at_ms = ? WHERE store_id = ? AND id = ?');
                        $dec->execute([$qty, $nowMs, $storeId, $addonId]);
                        $decrementedAddons[] = ['variant_id' => $addonId, 'qty' => $qty];
                    }
                    $addonCount++;
                }
            } else {
                $avail = (int)$prod['stok'];
                // Konvensi stok tak terbatas Kasir KU: stok < 0 (mis. -1 / INT_MAX)
                $isUnlimited = ($avail < 0 || $avail >= 999999);
                if (!$isUnlimited) {
                    if ($avail < $qty) {
                        $pdo->rollBack();
                        kasirku_error("Stok '{$itemName}' tidak mencukupi (sisa {$avail}).", 409, 'OUT_OF_STOCK');
                    }
                    $dec = $pdo->prepare('UPDATE products SET stok = stok - ?, updated_at_ms = ? WHERE store_id = ? AND id = ?');
                    $dec->execute([$qty, $nowMs, $storeId, $productId]);
                }
            }

            $variantLabel = implode(', ', $variantLabels);
            if (function_exists('mb_substr')) {
                $variantLabel = mb_substr($variantLabel, 0, 250, 'UTF-8');
            } else {
                $variantLabel = substr($variantLabel, 0, 250);
            }

            $lineTotal = $unitPrice * $qty;
            $subtotal += $lineTotal;
            $computedItems[] = [
                'id' => kasirku_v2_uuid('oi'),
                'product_id' => $productId,
                'variant_id' => $variantId,
                'item_name' => $itemName,
                'variant_label' => $variantLabel,
                'unit_price' => $unitPrice,
                'qty' => $qty,
                'item_note' => $itemNote,
                'line_total' => $lineTotal,
            ];
        }

        if (count($computedItems) === 0) {
            $pdo->rollBack();
            kasirku_error('Item pesanan tidak valid.', 422, 'EMPTY_ITEMS');
        }
        if (count($decrementedAddons) > 0) {
            kasirku_v2_save_order_addons($orderId, $decrementedAddons);
        }

        // Ambil setting biaya layanan & pajak dari store_settings
        $setStmt = $pdo->prepare(
            'SELECT service_fee_enabled, service_fee_type, service_fee_value, tax_enabled, tax_percent
             FROM store_settings WHERE store_id = ? LIMIT 1'
        );
        $setStmt->execute([$storeId]);
        $settings = $setStmt->fetch(PDO::FETCH_ASSOC) ?: [];

        $discountTotal = 0; // Validasi promo/diskon server-side dapat diperluas aman di sini
        $afterDiscount = max(0, $subtotal - $discountTotal);
        $serviceFee = !empty($settings['service_fee_enabled'])
            ? kasirku_v2_compute_fee((string)($settings['service_fee_type'] ?? 'NOMINAL'), (int)($settings['service_fee_value'] ?? 0), $afterDiscount)
            : 0;
        $taxAmount = !empty($settings['tax_enabled'])
            ? (int)round(($afterDiscount + $serviceFee) * (((float)($settings['tax_percent'] ?? 0)) / 100.0))
            : 0;

        $paymentFee = 0;
        $paymentConfig = null;
        if ($paymentMethod !== 'TUNAI') {
            if ($paymentMethodId !== '') {
                $pmStmt = $pdo->prepare(
                    'SELECT * FROM payment_methods_config WHERE store_id = ? AND id = ? AND method_type = ? AND is_active = 1 LIMIT 1'
                );
                $pmStmt->execute([$storeId, $paymentMethodId, $paymentMethod]);
                $paymentConfig = $pmStmt->fetch(PDO::FETCH_ASSOC) ?: null;
            }
            if (!$paymentConfig) {
                $pmStmt = $pdo->prepare(
                    'SELECT * FROM payment_methods_config WHERE store_id = ? AND method_type = ? AND is_active = 1 ORDER BY sort_order ASC LIMIT 1'
                );
                $pmStmt->execute([$storeId, $paymentMethod]);
                $paymentConfig = $pmStmt->fetch(PDO::FETCH_ASSOC) ?: null;
            }
            if ($paymentConfig) {
                $paymentMethodId = (string)$paymentConfig['id'];
                $paymentFee = kasirku_v2_compute_fee(
                    (string)$paymentConfig['fee_type'],
                    (int)$paymentConfig['fee_value'],
                    $afterDiscount + $serviceFee + $taxAmount
                );
            }
        }

        $grandTotal = max(0, $afterDiscount + $serviceFee + $taxAmount + $paymentFee);

        // 2. Nomor antrean atomik FIFO per outlet & hari
        $queue = kasirku_v2_next_queue($pdo, $storeId, $queueDate);

        $orderStatus = 'MENUNGGU_VALIDASI';
        $paymentStatus = $paymentMethod === 'TUNAI' ? 'UNPAID' : 'WAITING_ACCEPTANCE';

        $insOrder = $pdo->prepare(
            'INSERT INTO orders (
                id, store_id, source, queue_date, queue_seq, queue_code,
                service_mode, table_code, customer_name, customer_whatsapp, customer_note,
                payment_method, payment_method_id, payment_status, order_status,
                subtotal, discount_total, service_fee, tax_amount, payment_fee, grand_total,
                tracking_token_hash, created_by, created_at_ms, updated_at_ms
             ) VALUES (
                ?, ?, ?, ?, ?, ?,
                ?, ?, ?, ?, ?,
                ?, ?, ?, ?,
                ?, ?, ?, ?, ?, ?,
                ?, ?, ?, ?
             )'
        );
        $insOrder->execute([
            $orderId, $storeId, $source, $queue['queue_date'], $queue['queue_seq'], $queue['queue_code'],
            $serviceMode, $tableCode, $customerName, $customerWa, $customerNote,
            $paymentMethod, $paymentMethodId, $paymentStatus, $orderStatus,
            $subtotal, $discountTotal, $serviceFee, $taxAmount, $paymentFee, $grandTotal,
            $trackingHash, $actorUserId, $nowMs, $nowMs,
        ]);

        $insItem = $pdo->prepare(
            'INSERT INTO order_items (
                id, store_id, order_id, product_id, variant_id, item_name, variant_label, unit_price, qty, item_note, line_total
             ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
        );
        foreach ($computedItems as $ci) {
            $insItem->execute([
                $ci['id'], $storeId, $orderId, $ci['product_id'], $ci['variant_id'],
                $ci['item_name'], $ci['variant_label'], $ci['unit_price'], $ci['qty'],
                $ci['item_note'], $ci['line_total'],
            ]);
        }

        $eventPayload = [
            'order_id' => $orderId,
            'queue_code' => $queue['queue_code'],
            'queue_seq' => $queue['queue_seq'],
            'customer_name' => $customerName,
            'service_mode' => $serviceMode,
            'table_code' => $tableCode,
            'payment_method' => $paymentMethod,
            'grand_total' => $grandTotal,
            'order_status' => $orderStatus,
            'source' => $source,
        ];
        $eventId = kasirku_v2_emit_event(
            $pdo,
            $storeId,
            $orderId,
            'NEW_ORDER',
            $eventPayload,
            'new_' . $orderId
        );

        kasirku_v2_audit($pdo, $storeId, $actorUserId, $actorRole, 'orders', $orderId, 'CREATE_ORDER', $source, [], $eventPayload);
        $pdo->commit();

        return [
            'ok' => true,
            'order_id' => $orderId,
            'queue_date' => $queue['queue_date'],
            'queue_seq' => $queue['queue_seq'],
            'queue_code' => $queue['queue_code'],
            'service_mode' => $serviceMode,
            'table_code' => $tableCode,
            'payment_method' => $paymentMethod,
            'payment_status' => $paymentStatus,
            'order_status' => $orderStatus,
            'subtotal' => $subtotal,
            'service_fee' => $serviceFee,
            'tax_amount' => $taxAmount,
            'payment_fee' => $paymentFee,
            'grand_total' => $grandTotal,
            'tracking_token' => $trackingToken,
            'event_id' => $eventId,
            'items' => $computedItems,
            'payment_config' => $paymentConfig ? [
                'id' => (string)$paymentConfig['id'],
                'method_type' => (string)$paymentConfig['method_type'],
                'label' => (string)$paymentConfig['label'],
                'bank_name' => (string)$paymentConfig['bank_name'],
                'account_number' => (string)$paymentConfig['account_number'],
                'account_holder' => (string)$paymentConfig['account_holder'],
                'qris_image_url' => (string)$paymentConfig['qris_image_url'],
                'instructions' => (string)$paymentConfig['instructions'],
                'policy_note' => 'Khusus pembayaran transaksi fisik barang/jasa/reservasi toko.',
            ] : null,
        ];
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        error_log('[kasirku][v2][create_order] ' . $e->getMessage());
        kasirku_error('Gagal membuat pesanan baru di server.', 500, 'ORDER_CREATE_FAILED');
    }
}

function kasirku_v2_dispatch_routes(PDO $pdo, array $config, string $method, string $route, array $body): bool
{
    // --- A. Info Rilis Aman Google Play In-App Update (Public) ---
    if ($method === 'GET' && $route === '/app/release-info') {
        $row = null;
        try {
            $stmt = $pdo->prepare(
                "SELECT latest_version_code, min_supported_version_code, latest_version_name,
                        update_priority, changelog_md, play_store_url, updated_at_ms
                 FROM app_releases
                 WHERE platform = 'android' AND is_active = 1
                 ORDER BY latest_version_code DESC LIMIT 1"
            );
            $stmt->execute();
            $row = $stmt->fetch(PDO::FETCH_ASSOC) ?: null;
        } catch (Throwable $ignore) {
            $row = null;
        }
        kasirku_json_response([
            'ok' => true,
            'platform' => 'android',
            'latest_version_code' => (int)($row['latest_version_code'] ?? ($config['latest_app_version_code'] ?? 1)),
            'min_supported_version_code' => (int)($row['min_supported_version_code'] ?? ($config['min_app_version_code'] ?? 1)),
            'latest_version_name' => (string)($row['latest_version_name'] ?? '1.0'),
            'update_priority' => max(0, min(5, (int)($row['update_priority'] ?? 0))),
            'changelog_md' => (string)($row['changelog_md'] ?? ''),
            'play_store_url' => (string)($row['play_store_url'] ?? 'https://play.google.com/store/apps/details?id=com.aistudio.kasirku.mreugj'),
            'distribution_mode' => 'PLAY_STORE_ONLY',
        ]);
    }

    // --- B. Public QR Meja / Web Self-Order Menu ---
    if ($method === 'GET' && $route === '/public/menu') {
        $storeId = trim((string)($_GET['outlet'] ?? ''));
        $tableCode = strtoupper(trim((string)($_GET['table'] ?? '')));
        $version = (int)($_GET['v'] ?? 0);
        $sig = trim((string)($_GET['sig'] ?? ''));

        if ($storeId === '') {
            kasirku_error('Parameter outlet wajib diisi.', 422, 'MISSING_OUTLET');
        }
        if (!kasirku_v2_flag_enabled($pdo, $storeId, 'self_order_enabled', true)) {
            kasirku_error('Self-Order sedang dinonaktifkan oleh toko.', 403, 'FEATURE_DISABLED');
        }

        $tableInfo = null;
        if ($tableCode !== '') {
            $tStmt = $pdo->prepare(
                'SELECT table_code, table_name, capacity, token_version, is_active
                 FROM outlet_tables WHERE store_id = ? AND table_code = ? LIMIT 1'
            );
            $tStmt->execute([$storeId, $tableCode]);
            $tableRow = $tStmt->fetch(PDO::FETCH_ASSOC);
            if (!$tableRow || ((int)$tableRow['is_active']) !== 1) {
                kasirku_error('Meja tidak ditemukan atau sedang dinonaktifkan.', 404, 'TABLE_INACTIVE');
            }
            $expectedVer = (int)$tableRow['token_version'];
            if ($version !== $expectedVer || !kasirku_v2_verify_table_signature($storeId, $tableCode, $expectedVer, $sig, $config)) {
                kasirku_error('Tanda tangan QR meja tidak valid atau sudah dirotasi. Silakan scan QR terbaru.', 403, 'INVALID_TABLE_SIGNATURE');
            }
            $tableInfo = [
                'table_code' => (string)$tableRow['table_code'],
                'table_name' => (string)$tableRow['table_name'],
                'capacity' => (int)$tableRow['capacity'],
            ];
        }

        $sStmt = $pdo->prepare('SELECT nama_warung, alamat, no_telepon, logo_url, service_fee_enabled, service_fee_type, service_fee_value, tax_enabled, tax_percent FROM store_settings WHERE store_id = ? LIMIT 1');
        $sStmt->execute([$storeId]);
        $store = $sStmt->fetch(PDO::FETCH_ASSOC) ?: null;

        $pStmt = $pdo->prepare('SELECT id, kode_barcode, nama_produk, kategori, harga_jual, stok, satuan, foto_url FROM products WHERE store_id = ? ORDER BY kategori ASC, nama_produk ASC');
        $pStmt->execute([$storeId]);
        $products = $pStmt->fetchAll(PDO::FETCH_ASSOC) ?: [];

        $vStmt = $pdo->prepare('SELECT id, product_id, sku, variant_name, attributes_json, harga_jual, stok, is_unlimited FROM product_variants WHERE store_id = ? AND is_active = 1');
        $vStmt->execute([$storeId]);
        $variants = $vStmt->fetchAll(PDO::FETCH_ASSOC) ?: [];

        $pmStmt = $pdo->prepare('SELECT id, method_type, label, bank_name, account_number, account_holder, qris_image_url, fee_type, fee_value, instructions FROM payment_methods_config WHERE store_id = ? AND is_active = 1 ORDER BY sort_order ASC');
        $pmStmt->execute([$storeId]);
        $paymentMethods = $pmStmt->fetchAll(PDO::FETCH_ASSOC) ?: [];

        kasirku_json_response([
            'ok' => true,
            'outlet' => $storeId,
            'table' => $tableInfo,
            'store' => $store,
            'products' => $products,
            'variants' => $variants,
            'payment_methods' => $paymentMethods,
            'payment_policy_note' => 'QRIS & Transfer Bank hanya untuk pembayaran barang, jasa, atau reservasi fisik toko.',
        ]);
    }

    // --- C. Public Create Order (QR Meja / Web Self-Order) ---
    if ($method === 'POST' && $route === '/public/orders') {
        $storeId = trim((string)($body['outlet'] ?? ''));
        if ($storeId === '') {
            kasirku_error('Field outlet wajib diisi.', 422, 'MISSING_OUTLET');
        }
        if (!kasirku_v2_flag_enabled($pdo, $storeId, 'self_order_enabled', true)) {
            kasirku_error('Self-Order sedang dinonaktifkan sementara.', 403, 'FEATURE_DISABLED');
        }

        $source = 'WEB_SELF_ORDER';
        $serviceMode = strtoupper(trim((string)($body['service_mode'] ?? 'TAKE_AWAY')));
        $tableCode = strtoupper(trim((string)($body['table_code'] ?? '')));
        if ($serviceMode === 'DINE_IN' && $tableCode !== '') {
            $version = (int)($body['v'] ?? 0);
            $sig = trim((string)($body['sig'] ?? ''));
            $tStmt = $pdo->prepare('SELECT token_version, is_active FROM outlet_tables WHERE store_id = ? AND table_code = ? LIMIT 1');
            $tStmt->execute([$storeId, $tableCode]);
            $tableRow = $tStmt->fetch(PDO::FETCH_ASSOC);
            if (!$tableRow || ((int)$tableRow['is_active']) !== 1) {
                kasirku_error('Meja tidak aktif atau tidak ditemukan.', 404, 'TABLE_INACTIVE');
            }
            $expectedVer = (int)$tableRow['token_version'];
            if ($version !== $expectedVer || !kasirku_v2_verify_table_signature($storeId, $tableCode, $expectedVer, $sig, $config)) {
                kasirku_error('QR meja tidak valid atau sudah dirotasi.', 403, 'INVALID_TABLE_SIGNATURE');
            }
            $source = 'QR_MEJA';
        }

        $idemKey = kasirku_get_header('Idempotency-Key');
        kasirku_v2_idempotency_replay($pdo, $storeId, '/public/orders', $idemKey, $body);
        $resp = kasirku_v2_create_order($pdo, $config, $storeId, $source, $body, '', 'CUSTOMER');
        kasirku_v2_idempotency_save($pdo, $storeId, '/public/orders', $idemKey, $body, 201, $resp);
        kasirku_json_response($resp, 201);
    }

    // --- D. Public Upload Bukti Bayar Non-Tunai (Private Storage) ---
    if ($method === 'POST' && preg_match('#^/public/orders/([a-zA-Z0-9_-]+)/payment-proof$#', $route, $m)) {
        $orderId = $m[1];
        $trackingToken = trim((string)($_POST['tracking_token'] ?? kasirku_get_header('X-Order-Token')));
        if ($trackingToken === '') {
            kasirku_error('Token pelacakan pesanan diperlukan.', 401, 'MISSING_TRACKING_TOKEN');
        }
        $tokenHash = hash('sha256', $trackingToken);

        $oStmt = $pdo->prepare(
            'SELECT * FROM orders WHERE id = ? AND tracking_token_hash = ? AND is_deleted = 0 LIMIT 1'
        );
        $oStmt->execute([$orderId, $tokenHash]);
        $order = $oStmt->fetch(PDO::FETCH_ASSOC);
        if (!$order) {
            kasirku_error('Pesanan tidak ditemukan atau token tidak valid.', 404, 'ORDER_NOT_FOUND');
        }
        if (strtoupper((string)$order['payment_method']) === 'TUNAI') {
            kasirku_error('Pesanan Tunai tidak memerlukan bukti transfer.', 422, 'NOT_NON_CASH_ORDER');
        }
        if ((string)$order['order_status'] !== 'MENUNGGU_UPLOAD_BUKTI') {
            kasirku_error('Status pesanan tidak menerima unggahan bukti saat ini.', 409, 'INVALID_ORDER_STATUS');
        }
        if (empty($_FILES['proof']) || !is_array($_FILES['proof'])) {
            kasirku_error('File gambar bukti pembayaran wajib diunggah pada field proof.', 422, 'MISSING_FILE');
        }

        $saved = kasirku_v2_save_private_proof($_FILES['proof'], $config);
        $nowMs = kasirku_now_ms();
        $storeId = (string)$order['store_id'];
        $paymentId = kasirku_v2_uuid('pay');

        $pdo->beginTransaction();
        try {
            $ins = $pdo->prepare(
                'INSERT INTO order_payments (id, store_id, order_id, payment_method, amount, proof_storage_key, proof_mime, proof_size, review_status, created_at_ms)
                 VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)'
            );
            $ins->execute([
                $paymentId, $storeId, $orderId, (string)$order['payment_method'],
                (int)$order['grand_total'], $saved['storage_key'], $saved['mime'],
                $saved['size'], 'PENDING', $nowMs,
            ]);

            $upd = $pdo->prepare(
                "UPDATE orders SET order_status = 'MENUNGGU_VALIDASI_BAYAR', payment_status = 'WAITING_VALIDATION', updated_at_ms = ?, version = version + 1
                 WHERE store_id = ? AND id = ?"
            );
            $upd->execute([$nowMs, $storeId, $orderId]);

            $eventId = kasirku_v2_emit_event(
                $pdo,
                $storeId,
                $orderId,
                'PAYMENT_PROOF_UPLOADED',
                [
                    'order_id' => $orderId,
                    'payment_id' => $paymentId,
                    'queue_code' => (string)$order['queue_code'],
                    'customer_name' => (string)$order['customer_name'],
                    'service_mode' => (string)$order['service_mode'],
                    'payment_method' => (string)$order['payment_method'],
                    'order_status' => 'MENUNGGU_VALIDASI_BAYAR',
                ],
                'proof_' . $paymentId
            );
            $pdo->commit();
        } catch (Throwable $e) {
            if ($pdo->inTransaction()) {
                $pdo->rollBack();
            }
            $orphanPath = kasirku_v2_resolve_private_proof_path((string)($saved['storage_key'] ?? ''));
            if ($orphanPath !== null && is_file($orphanPath)) {
                @unlink($orphanPath);
            }
            error_log('[kasirku][v2][proof_upload] ' . $e->getMessage());
            kasirku_error('Gagal menyimpan data bukti bayar.', 500, 'PROOF_SAVE_FAILED');
        }

        kasirku_json_response([
            'ok' => true,
            'order_id' => $orderId,
            'payment_id' => $paymentId,
            'order_status' => 'MENUNGGU_VALIDASI_BAYAR',
            'payment_status' => 'WAITING_VALIDATION',
            'event_id' => $eventId,
            'proof_size_bytes' => (int)($saved['size'] ?? 0),
            'original_size_bytes' => (int)($saved['original_size'] ?? 0),
            'compressed' => (bool)($saved['compressed'] ?? false),
        ], 201);
    }

    // --- E. Public Status Tracking ---
    if ($method === 'GET' && preg_match('#^/public/orders/([a-zA-Z0-9_-]+)/status$#', $route, $m)) {
        $orderId = $m[1];
        $trackingToken = trim((string)($_GET['token'] ?? kasirku_get_header('X-Order-Token')));
        if ($trackingToken === '') {
            kasirku_error('Token pelacakan pesanan diperlukan.', 401, 'MISSING_TRACKING_TOKEN');
        }
        $stmt = $pdo->prepare(
            'SELECT id, queue_date, queue_seq, queue_code, service_mode, table_code, customer_name,
                    payment_method, payment_status, order_status, grand_total, rejection_reason,
                    is_edited, is_deleted, updated_at_ms
             FROM orders WHERE id = ? AND tracking_token_hash = ? LIMIT 1'
        );
        $stmt->execute([$orderId, hash('sha256', $trackingToken)]);
        $order = $stmt->fetch(PDO::FETCH_ASSOC);
        if (!$order) {
            kasirku_error('Pesanan tidak ditemukan.', 404, 'ORDER_NOT_FOUND');
        }
        kasirku_json_response(['ok' => true, 'order' => $order]);
    }

    // =========================================================================
    // AUTHENTICATED ROUTES (Kasir / Admin / Owner — JWT Wajib, Scoped store_id)
    // =========================================================================
    $v2AuthPrefixes = [
        '/orders', '/notifications/', '/tables', '/payment-methods',
        '/variants', '/reservations', '/fcm/', '/feature-flags', '/audit-logs', '/web-meta',
    ];
    $matchesV2Auth = false;
    foreach ($v2AuthPrefixes as $prefix) {
        if ($route === rtrim($prefix, '/') || str_starts_with($route, $prefix)) {
            $matchesV2Auth = true;
            break;
        }
    }
    if (!$matchesV2Auth) {
        return false;
    }

    $authUser = kasirku_require_auth($pdo, $config);
    $storeId = (string)$authUser['store_id'];
    $actorId = (string)$authUser['id'];
    $actorRole = (string)($authUser['role'] ?? 'Kasir');

    // --- 1. Menu Pesanan Terpadu (FIFO queue_seq ASC) ---
    if ($method === 'GET' && $route === '/orders') {
        kasirku_v2_expire_unpaid_orders($pdo, $storeId);
        $queueDate = trim((string)($_GET['date'] ?? date('Y-m-d')));
        $statusFilter = strtoupper(trim((string)($_GET['status'] ?? '')));
        $search = trim((string)($_GET['q'] ?? ''));

        $sql = 'SELECT * FROM orders WHERE store_id = ? AND queue_date = ?';
        $params = [$storeId, $queueDate];
        if ($statusFilter !== '' && $statusFilter !== 'SEMUA') {
            $sql .= ' AND order_status = ?';
            $params[] = $statusFilter;
        }
        if ($search !== '') {
            $sql .= ' AND (queue_code LIKE ? OR customer_name LIKE ? OR customer_whatsapp LIKE ?)';
            $like = '%' . $search . '%';
            $params[] = $like;
            $params[] = $like;
            $params[] = $like;
        }
        $sql .= ' ORDER BY queue_seq ASC LIMIT 300';

        $stmt = $pdo->prepare($sql);
        $stmt->execute($params);
        $orders = $stmt->fetchAll(PDO::FETCH_ASSOC) ?: [];
        if (count($orders) > 0) {
            $orderIds = array_values(array_filter(array_map(fn($o) => (string)($o['id'] ?? ''), $orders), fn($id) => $id !== ''));
            $itemsByOrder = [];
            if (count($orderIds) > 0) {
                $placeholders = implode(',', array_fill(0, count($orderIds), '?'));
                $itemStmt = $pdo->prepare(
                    "SELECT id, order_id, product_id, variant_id, item_name, variant_label, unit_price, qty, item_note, line_total
                     FROM order_items
                     WHERE store_id = ? AND order_id IN ($placeholders)
                     ORDER BY id ASC"
                );
                $itemStmt->execute(array_merge([$storeId], $orderIds));
                foreach ($itemStmt->fetchAll(PDO::FETCH_ASSOC) ?: [] as $itRow) {
                    $oid = (string)($itRow['order_id'] ?? '');
                    if (!isset($itemsByOrder[$oid])) {
                        $itemsByOrder[$oid] = [];
                    }
                    $itemsByOrder[$oid][] = $itRow;
                }
            }
            foreach ($orders as &$ordRow) {
                $oid = (string)($ordRow['id'] ?? '');
                $ordRow['items'] = $itemsByOrder[$oid] ?? [];
                $ordStatus = (string)($ordRow['order_status'] ?? '');
                $ordPay = strtoupper((string)($ordRow['payment_method'] ?? 'TUNAI'));
                $ordRow['payment_deadline_ms'] = ($ordStatus === 'MENUNGGU_UPLOAD_BUKTI' && $ordPay !== 'TUNAI' && (int)($ordRow['updated_at_ms'] ?? 0) > 0)
                    ? ((int)$ordRow['updated_at_ms'] + KASIRKU_V2_PAYMENT_TIMEOUT_MS)
                    : 0;
            }
            unset($ordRow);
        }
        kasirku_json_response(['ok' => true, 'date' => $queueDate, 'server_now_ms' => kasirku_now_ms(), 'orders' => $orders]);
    }

    if ($method === 'POST' && $route === '/orders') {
        $idemKey = kasirku_get_header('Idempotency-Key');
        kasirku_v2_idempotency_replay($pdo, $storeId, '/orders', $idemKey, $body);
        $resp = kasirku_v2_create_order($pdo, $config, $storeId, 'POS_CASHIER', $body, $actorId, $actorRole);
        kasirku_v2_idempotency_save($pdo, $storeId, '/orders', $idemKey, $body, 201, $resp);
        kasirku_json_response($resp, 201);
    }

    if ($method === 'POST' && preg_match('#^/orders/([a-zA-Z0-9_-]+)/status$#', $route, $m)) {
        $orderId = $m[1];
        $targetStatus = strtoupper(trim((string)($body['status'] ?? '')));
        $reason = substr(trim((string)($body['reason'] ?? '')), 0, 255);

        $stmt = $pdo->prepare('SELECT * FROM orders WHERE store_id = ? AND id = ? LIMIT 1');
        $stmt->execute([$storeId, $orderId]);
        $order = $stmt->fetch(PDO::FETCH_ASSOC);
        if (!$order) {
            kasirku_error('Pesanan tidak ditemukan.', 404, 'ORDER_NOT_FOUND');
        }
        $currentStatus = (string)$order['order_status'];
        $allowed = kasirku_v2_allowed_transitions((string)$order['payment_method']);
        if (!isset($allowed[$currentStatus]) || !in_array($targetStatus, $allowed[$currentStatus], true)) {
            kasirku_error("Transisi status dari {$currentStatus} ke {$targetStatus} tidak diizinkan.", 409, 'INVALID_TRANSITION');
        }

        $nowMs = kasirku_now_ms();
        $newPayStatus = (string)$order['payment_status'];
        if ($targetStatus === 'MENUNGGU_UPLOAD_BUKTI') {
            $newPayStatus = 'WAITING_PROOF';
        } elseif ($targetStatus === 'DIPROSES' || $targetStatus === 'SIAP_DIAMBIL' || $targetStatus === 'SELESAI') {
            $newPayStatus = 'PAID';
        } elseif ($targetStatus === 'DITOLAK') {
            $newPayStatus = 'REJECTED';
        }

        $upd = $pdo->prepare(
            'UPDATE orders SET order_status = ?, payment_status = ?, rejection_reason = ?, updated_at_ms = ?, version = version + 1
             WHERE store_id = ? AND id = ?'
        );
        $upd->execute([$targetStatus, $newPayStatus, $reason, $nowMs, $storeId, $orderId]);

        $eventId = kasirku_v2_emit_event($pdo, $storeId, $orderId, 'ORDER_STATUS_CHANGED', [
            'order_id' => $orderId,
            'queue_code' => (string)$order['queue_code'],
            'order_status' => $targetStatus,
            'payment_status' => $newPayStatus,
            'reason' => $reason,
        ]);
        kasirku_v2_audit($pdo, $storeId, $actorId, $actorRole, 'orders', $orderId, 'STATUS_' . $targetStatus, $reason,
            ['order_status' => $currentStatus], ['order_status' => $targetStatus]);

        kasirku_json_response([
            'ok' => true,
            'order_id' => $orderId,
            'order_status' => $targetStatus,
            'payment_status' => $newPayStatus,
            'event_id' => $eventId,
        ]);
    }

    if ($method === 'POST' && preg_match('#^/orders/([a-zA-Z0-9_-]+)/verify-payment$#', $route, $m)) {
        $orderId = $m[1];
        $decision = strtoupper(trim((string)($body['decision'] ?? '')));
        $reason = substr(trim((string)($body['reason'] ?? '')), 0, 255);
        if (!in_array($decision, ['APPROVE', 'REJECT'], true)) {
            kasirku_error('Keputusan harus APPROVE atau REJECT.', 422, 'INVALID_DECISION');
        }
        if ($decision === 'REJECT' && $reason === '') {
            kasirku_error('Alasan penolakan bukti bayar wajib diisi.', 422, 'MISSING_REASON');
        }

        $stmt = $pdo->prepare('SELECT * FROM orders WHERE store_id = ? AND id = ? LIMIT 1');
        $stmt->execute([$storeId, $orderId]);
        $order = $stmt->fetch(PDO::FETCH_ASSOC);
        if (!$order) {
            kasirku_error('Pesanan tidak ditemukan.', 404, 'ORDER_NOT_FOUND');
        }
        if ((string)$order['order_status'] !== 'MENUNGGU_VALIDASI_BAYAR') {
            kasirku_error('Pesanan tidak sedang menunggu validasi pembayaran.', 409, 'INVALID_ORDER_STATUS');
        }

        $nowMs = kasirku_now_ms();
        $newOrderStatus = $decision === 'APPROVE' ? 'DIPROSES' : 'MENUNGGU_UPLOAD_BUKTI';
        $newPayStatus = $decision === 'APPROVE' ? 'PAID' : 'REJECTED';

        $pdo->beginTransaction();
        try {
            $pdo->prepare(
                'UPDATE orders SET order_status = ?, payment_status = ?, rejection_reason = ?, updated_at_ms = ?, version = version + 1
                 WHERE store_id = ? AND id = ?'
            )->execute([$newOrderStatus, $newPayStatus, $decision === 'REJECT' ? $reason : '', $nowMs, $storeId, $orderId]);

            $pdo->prepare(
                "UPDATE order_payments SET review_status = ?, reviewed_by = ?, reviewed_at_ms = ?, reject_reason = ?
                 WHERE store_id = ? AND order_id = ? AND review_status = 'PENDING'"
            )->execute([$decision === 'APPROVE' ? 'APPROVED' : 'REJECTED', $actorId, $nowMs, $reason, $storeId, $orderId]);

            $eventId = kasirku_v2_emit_event($pdo, $storeId, $orderId, 'ORDER_STATUS_CHANGED', [
                'order_id' => $orderId,
                'queue_code' => (string)$order['queue_code'],
                'order_status' => $newOrderStatus,
                'payment_status' => $newPayStatus,
                'reason' => $reason,
            ]);
            kasirku_v2_audit($pdo, $storeId, $actorId, $actorRole, 'order_payments', $orderId, 'VERIFY_' . $decision, $reason,
                ['order_status' => (string)$order['order_status']], ['order_status' => $newOrderStatus]);
            $pdo->commit();
        } catch (Throwable $e) {
            if ($pdo->inTransaction()) {
                $pdo->rollBack();
            }
            error_log('[kasirku][v2][verify_payment] ' . $e->getMessage());
            kasirku_error('Gagal memvalidasi pembayaran.', 500, 'VERIFY_FAILED');
        }

        kasirku_json_response([
            'ok' => true,
            'order_id' => $orderId,
            'order_status' => $newOrderStatus,
            'payment_status' => $newPayStatus,
            'event_id' => $eventId,
        ]);
    }

    if ($method === 'GET' && preg_match('#^/orders/([a-zA-Z0-9_-]+)/payment-proof$#', $route, $m)) {
        $orderId = $m[1];
        $stmt = $pdo->prepare(
            'SELECT proof_storage_key, proof_mime FROM order_payments
             WHERE store_id = ? AND order_id = ? ORDER BY created_at_ms DESC LIMIT 1'
        );
        $stmt->execute([$storeId, $orderId]);
        $proof = $stmt->fetch(PDO::FETCH_ASSOC);
        if (!$proof || empty($proof['proof_storage_key'])) {
            kasirku_error('Bukti pembayaran belum tersedia.', 404, 'PROOF_NOT_FOUND');
        }
        $fullPath = kasirku_v2_resolve_private_proof_path((string)$proof['proof_storage_key']);
        if ($fullPath === null) {
            kasirku_error('File bukti pembayaran tidak ditemukan.', 404, 'PROOF_FILE_MISSING');
        }
        header('X-Content-Type-Options: nosniff');
        header('Cache-Control: private, no-store');
        header('Content-Type: ' . ((string)$proof['proof_mime'] ?: 'application/octet-stream'));
        header('Content-Length: ' . filesize($fullPath));
        readfile($fullPath);
        exit;
    }

    if ($method === 'POST' && preg_match('#^/orders/([a-zA-Z0-9_-]+)/edit$#', $route, $m)) {
        kasirku_require_admin($authUser);
        $orderId = $m[1];
        $reason = substr(trim((string)($body['reason'] ?? '')), 0, 255);
        if ($reason === '') {
            kasirku_error('Alasan edit pesanan/transaksi wajib diisi.', 422, 'MISSING_REASON');
        }
        $stmt = $pdo->prepare('SELECT * FROM orders WHERE store_id = ? AND id = ? LIMIT 1');
        $stmt->execute([$storeId, $orderId]);
        $order = $stmt->fetch(PDO::FETCH_ASSOC);
        if (!$order) {
            kasirku_error('Pesanan tidak ditemukan.', 404, 'ORDER_NOT_FOUND');
        }

        $newNote = array_key_exists('customer_note', $body)
            ? substr(trim((string)$body['customer_note']), 0, 1000)
            : (string)$order['customer_note'];
        $newName = array_key_exists('customer_name', $body)
            ? substr(trim((string)$body['customer_name']), 0, 150)
            : (string)$order['customer_name'];
        $nowMs = kasirku_now_ms();

        $pdo->prepare(
            'UPDATE orders SET customer_name = ?, customer_note = ?, is_edited = 1, updated_at_ms = ?, version = version + 1
             WHERE store_id = ? AND id = ?'
        )->execute([$newName, $newNote, $nowMs, $storeId, $orderId]);

        kasirku_v2_emit_event($pdo, $storeId, $orderId, 'ORDER_EDITED', [
            'order_id' => $orderId, 'queue_code' => (string)$order['queue_code'], 'reason' => $reason,
        ]);
        kasirku_v2_audit($pdo, $storeId, $actorId, $actorRole, 'orders', $orderId, 'EDIT_ORDER', $reason,
            ['customer_name' => $order['customer_name'], 'customer_note' => $order['customer_note']],
            ['customer_name' => $newName, 'customer_note' => $newNote]);

        kasirku_json_response(['ok' => true, 'order_id' => $orderId, 'is_edited' => true]);
    }

    if ($method === 'POST' && preg_match('#^/orders/([a-zA-Z0-9_-]+)/delete$#', $route, $m)) {
        kasirku_require_admin($authUser);
        $orderId = $m[1];
        $reason = substr(trim((string)($body['reason'] ?? '')), 0, 255);
        $restoreStock = !empty($body['restore_stock']);
        if ($reason === '') {
            kasirku_error('Alasan penghapusan wajib diisi.', 422, 'MISSING_REASON');
        }
        $nowMs = kasirku_now_ms();
        $pdo->beginTransaction();
        try {
            $stmt = $pdo->prepare('SELECT * FROM orders WHERE store_id = ? AND id = ? LIMIT 1 FOR UPDATE');
            $stmt->execute([$storeId, $orderId]);
            $order = $stmt->fetch(PDO::FETCH_ASSOC);
            if (!$order) {
                $pdo->rollBack();
                kasirku_error('Pesanan tidak ditemukan.', 404, 'ORDER_NOT_FOUND');
            }
            if ($restoreStock && ((int)$order['is_deleted']) === 0) {
                $itStmt = $pdo->prepare('SELECT product_id, variant_id, qty FROM order_items WHERE store_id = ? AND order_id = ?');
                $itStmt->execute([$storeId, $orderId]);
                foreach ($itStmt->fetchAll(PDO::FETCH_ASSOC) as $it) {
                    if (!empty($it['variant_id'])) {
                        $pdo->prepare('UPDATE product_variants SET stok = stok + ?, updated_at_ms = ? WHERE store_id = ? AND id = ? AND is_unlimited = 0')
                            ->execute([(int)$it['qty'], $nowMs, $storeId, (string)$it['variant_id']]);
                    } else {
                        $pdo->prepare('UPDATE products SET stok = stok + ?, updated_at_ms = ? WHERE store_id = ? AND id = ? AND stok >= 0 AND stok < 999999')
                            ->execute([(int)$it['qty'], $nowMs, $storeId, (string)$it['product_id']]);
                    }
                }
                kasirku_v2_restore_order_addons($pdo, $storeId, $orderId, $nowMs);
            }
            $pdo->prepare(
                "UPDATE orders SET is_deleted = 1, order_status = 'DIBATALKAN', deleted_reason = ?, updated_at_ms = ?, version = version + 1
                 WHERE store_id = ? AND id = ?"
            )->execute([$reason, $nowMs, $storeId, $orderId]);

            kasirku_v2_emit_event($pdo, $storeId, $orderId, 'ORDER_DELETED', [
                'order_id' => $orderId, 'queue_code' => (string)$order['queue_code'], 'reason' => $reason,
            ]);
            kasirku_v2_audit($pdo, $storeId, $actorId, $actorRole, 'orders', $orderId, 'DELETE_ORDER', $reason,
                ['is_deleted' => (int)$order['is_deleted']], ['is_deleted' => 1, 'restore_stock' => $restoreStock]);
            $pdo->commit();
        } catch (Throwable $e) {
            if ($pdo->inTransaction()) {
                $pdo->rollBack();
            }
            error_log('[kasirku][v2][delete_order] ' . $e->getMessage());
            kasirku_error('Gagal menghapus pesanan.', 500, 'ORDER_DELETE_FAILED');
        }
        kasirku_json_response(['ok' => true, 'order_id' => $orderId, 'is_deleted' => true, 'stock_restored' => $restoreStock]);
    }

    // --- 2. Polling Fallback Notifikasi Real-Time (dengan event_id dedup) ---
    if ($method === 'GET' && $route === '/notifications/events') {
        $sinceMs = max(0, (int)($_GET['since_ms'] ?? 0));
        $stmt = $pdo->prepare(
            'SELECT event_id, order_id, event_type, payload_json, created_at_ms
             FROM notification_events
             WHERE store_id = ? AND created_at_ms > ?
             ORDER BY created_at_ms ASC LIMIT 100'
        );
        $stmt->execute([$storeId, $sinceMs]);
        $events = [];
        foreach ($stmt->fetchAll(PDO::FETCH_ASSOC) as $row) {
            $events[] = [
                'event_id' => (string)$row['event_id'],
                'order_id' => (string)$row['order_id'],
                'event_type' => (string)$row['event_type'],
                'payload' => json_decode((string)$row['payload_json'], true) ?: [],
                'created_at_ms' => (int)$row['created_at_ms'],
            ];
        }
        kasirku_json_response(['ok' => true, 'server_time_ms' => kasirku_now_ms(), 'events' => $events]);
    }

    // --- 3. Meja Dine-In & QR Code Signed URL ---
    if ($method === 'GET' && $route === '/tables') {
        $stmt = $pdo->prepare('SELECT * FROM outlet_tables WHERE store_id = ? ORDER BY table_code ASC');
        $stmt->execute([$storeId]);
        $rows = [];
        foreach ($stmt->fetchAll(PDO::FETCH_ASSOC) as $r) {
            $r['qr_url'] = kasirku_v2_build_table_qr_url($storeId, (string)$r['table_code'], (int)$r['token_version'], $config);
            $rows[] = $r;
        }
        kasirku_json_response(['ok' => true, 'tables' => $rows]);
    }

    if ($method === 'POST' && $route === '/tables') {
        kasirku_require_admin($authUser);
        $tableCode = strtoupper(preg_replace('/[^a-zA-Z0-9_-]/', '', trim((string)($body['table_code'] ?? ''))) ?? '');
        $tableName = substr(trim((string)($body['table_name'] ?? '')), 0, 100);
        $capacity = max(1, min(100, (int)($body['capacity'] ?? 4)));
        $isActive = !isset($body['is_active']) || !empty($body['is_active']) ? 1 : 0;
        if ($tableCode === '' || $tableName === '') {
            kasirku_error('Kode meja dan nama meja wajib diisi.', 422, 'INVALID_TABLE');
        }
        $nowMs = kasirku_now_ms();
        $pdo->prepare(
            'INSERT INTO outlet_tables (store_id, table_code, table_name, capacity, token_version, is_active, updated_at_ms)
             VALUES (?, ?, ?, ?, 1, ?, ?)
             ON DUPLICATE KEY UPDATE table_name = VALUES(table_name), capacity = VALUES(capacity), is_active = VALUES(is_active), updated_at_ms = VALUES(updated_at_ms)'
        )->execute([$storeId, $tableCode, $tableName, $capacity, $isActive, $nowMs]);

        $vStmt = $pdo->prepare('SELECT token_version FROM outlet_tables WHERE store_id = ? AND table_code = ? LIMIT 1');
        $vStmt->execute([$storeId, $tableCode]);
        $tokenVersion = (int)($vStmt->fetchColumn() ?: 1);
        kasirku_v2_audit($pdo, $storeId, $actorId, $actorRole, 'outlet_tables', $tableCode, 'UPSERT_TABLE', 'Simpan meja', [], $body);

        kasirku_json_response([
            'ok' => true,
            'table_code' => $tableCode,
            'token_version' => $tokenVersion,
            'qr_url' => kasirku_v2_build_table_qr_url($storeId, $tableCode, $tokenVersion, $config),
        ]);
    }

    if ($method === 'POST' && preg_match('#^/tables/([a-zA-Z0-9_-]+)/rotate-token$#', $route, $m)) {
        kasirku_require_admin($authUser);
        $tableCode = strtoupper($m[1]);
        $nowMs = kasirku_now_ms();
        $upd = $pdo->prepare('UPDATE outlet_tables SET token_version = token_version + 1, updated_at_ms = ? WHERE store_id = ? AND table_code = ?');
        $upd->execute([$nowMs, $storeId, $tableCode]);
        if ($upd->rowCount() === 0) {
            kasirku_error('Meja tidak ditemukan.', 404, 'TABLE_NOT_FOUND');
        }
        $vStmt = $pdo->prepare('SELECT token_version FROM outlet_tables WHERE store_id = ? AND table_code = ? LIMIT 1');
        $vStmt->execute([$storeId, $tableCode]);
        $newVer = (int)$vStmt->fetchColumn();
        kasirku_v2_audit($pdo, $storeId, $actorId, $actorRole, 'outlet_tables', $tableCode, 'ROTATE_QR_TOKEN', 'Rotasi token QR meja', [], ['token_version' => $newVer]);

        kasirku_json_response([
            'ok' => true,
            'table_code' => $tableCode,
            'token_version' => $newVer,
            'qr_url' => kasirku_v2_build_table_qr_url($storeId, $tableCode, $newVer, $config),
        ]);
    }

    // --- 4. Pengaturan Pembayaran Non-Tunai Toko (QRIS & Multi-Bank) ---
    if ($method === 'GET' && $route === '/payment-methods') {
        $stmt = $pdo->prepare('SELECT * FROM payment_methods_config WHERE store_id = ? ORDER BY sort_order ASC, id ASC');
        $stmt->execute([$storeId]);
        kasirku_json_response([
            'ok' => true,
            'policy_note' => 'QRIS & Transfer Bank khusus untuk transaksi barang, jasa, atau reservasi fisik toko.',
            'payment_methods' => $stmt->fetchAll(PDO::FETCH_ASSOC) ?: [],
        ]);
    }

    if ($method === 'POST' && $route === '/payment-methods') {
        kasirku_require_admin($authUser);
        $id = trim((string)($body['id'] ?? '')) ?: kasirku_v2_uuid('pm');
        $methodType = strtoupper(trim((string)($body['method_type'] ?? '')));
        if (!in_array($methodType, ['QRIS', 'BANK_TRANSFER'], true)) {
            kasirku_error('method_type harus QRIS atau BANK_TRANSFER.', 422, 'INVALID_METHOD_TYPE');
        }
        $label = substr(trim((string)($body['label'] ?? '')), 0, 120);
        if ($label === '') {
            kasirku_error('Label metode pembayaran wajib diisi.', 422, 'MISSING_LABEL');
        }
        $feeType = strtoupper(trim((string)($body['fee_type'] ?? 'NOMINAL')));
        if (!in_array($feeType, ['NOMINAL', 'PERCENT'], true)) {
            $feeType = 'NOMINAL';
        }
        $qrisUrl = trim((string)($body['qris_image_url'] ?? ''));
        if ($qrisUrl !== '') {
            $parsedScheme = strtolower((string)parse_url($qrisUrl, PHP_URL_SCHEME));
            if ($parsedScheme !== 'https') {
                kasirku_error('URL gambar QRIS wajib menggunakan skema https://.', 422, 'INVALID_QRIS_URL');
            }
        }
        $nowMs = kasirku_now_ms();
        $pdo->prepare(
            'INSERT INTO payment_methods_config
                (id, store_id, method_type, label, bank_name, account_number, account_holder, qris_image_url, fee_type, fee_value, instructions, is_active, sort_order, updated_at_ms)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
             ON DUPLICATE KEY UPDATE
                method_type = VALUES(method_type), label = VALUES(label), bank_name = VALUES(bank_name),
                account_number = VALUES(account_number), account_holder = VALUES(account_holder),
                qris_image_url = VALUES(qris_image_url), fee_type = VALUES(fee_type), fee_value = VALUES(fee_value),
                instructions = VALUES(instructions), is_active = VALUES(is_active), sort_order = VALUES(sort_order), updated_at_ms = VALUES(updated_at_ms)'
        )->execute([
            $id, $storeId, $methodType, $label,
            substr(trim((string)($body['bank_name'] ?? '')), 0, 80),
            substr(trim((string)($body['account_number'] ?? '')), 0, 64),
            substr(trim((string)($body['account_holder'] ?? '')), 0, 120),
            $qrisUrl,
            $feeType,
            max(0, (int)($body['fee_value'] ?? 0)),
            trim((string)($body['instructions'] ?? '')),
            !isset($body['is_active']) || !empty($body['is_active']) ? 1 : 0,
            (int)($body['sort_order'] ?? 0),
            $nowMs,
        ]);
        kasirku_v2_audit($pdo, $storeId, $actorId, $actorRole, 'payment_methods_config', $id, 'UPSERT_PAYMENT_METHOD', $methodType, [], ['label' => $label]);
        kasirku_json_response(['ok' => true, 'id' => $id]);
    }

    // --- 5. Varian Produk Opsional ---
    if ($method === 'GET' && $route === '/variants') {
        $productId = trim((string)($_GET['product_id'] ?? ''));
        if ($productId !== '') {
            $stmt = $pdo->prepare('SELECT * FROM product_variants WHERE store_id = ? AND product_id = ? ORDER BY variant_name ASC');
            $stmt->execute([$storeId, $productId]);
        } else {
            $stmt = $pdo->prepare('SELECT * FROM product_variants WHERE store_id = ? ORDER BY product_id ASC, variant_name ASC');
            $stmt->execute([$storeId]);
        }
        kasirku_json_response(['ok' => true, 'variants' => $stmt->fetchAll(PDO::FETCH_ASSOC) ?: []]);
    }

    if ($method === 'POST' && $route === '/variants') {
        kasirku_require_admin($authUser);
        $id = trim((string)($body['id'] ?? '')) ?: kasirku_v2_uuid('var');
        $productId = trim((string)($body['product_id'] ?? ''));
        $variantName = substr(trim((string)($body['variant_name'] ?? '')), 0, 150);
        if ($productId === '' || $variantName === '') {
            kasirku_error('product_id dan variant_name wajib diisi.', 422, 'INVALID_VARIANT');
        }
        $attrs = is_array($body['attributes'] ?? null) ? json_encode($body['attributes'], JSON_UNESCAPED_UNICODE) : '{}';
        $nowMs = kasirku_now_ms();
        $pdo->prepare(
            'INSERT INTO product_variants
                (id, store_id, product_id, sku, variant_name, attributes_json, harga_beli, harga_jual, stok, is_unlimited, is_active, updated_at_ms)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
             ON DUPLICATE KEY UPDATE
                sku = VALUES(sku), variant_name = VALUES(variant_name), attributes_json = VALUES(attributes_json),
                harga_beli = VALUES(harga_beli), harga_jual = VALUES(harga_jual), stok = VALUES(stok),
                is_unlimited = VALUES(is_unlimited), is_active = VALUES(is_active), updated_at_ms = VALUES(updated_at_ms)'
        )->execute([
            $id, $storeId, $productId,
            substr(trim((string)($body['sku'] ?? '')), 0, 80),
            $variantName, (string)$attrs,
            max(0, (int)($body['harga_beli'] ?? 0)),
            max(0, (int)($body['harga_jual'] ?? 0)),
            max(0, (int)($body['stok'] ?? 0)),
            !empty($body['is_unlimited']) ? 1 : 0,
            !isset($body['is_active']) || !empty($body['is_active']) ? 1 : 0,
            $nowMs,
        ]);
        kasirku_json_response(['ok' => true, 'id' => $id]);
    }

    if ($method === 'POST' && $route === '/variants/adjust-stock') {
        $variantId = trim((string)($body['variant_id'] ?? ''));
        $newStock = (int)($body['new_stock'] ?? -1);
        $reason = substr(trim((string)($body['reason'] ?? '')), 0, 255);
        if ($variantId === '' || $newStock < 0 || $reason === '') {
            kasirku_error('variant_id, new_stock (>= 0), dan reason wajib diisi.', 422, 'INVALID_STOCK_ADJUST');
        }
        $stmt = $pdo->prepare('SELECT stok FROM product_variants WHERE store_id = ? AND id = ? LIMIT 1');
        $stmt->execute([$storeId, $variantId]);
        $oldStock = $stmt->fetchColumn();
        if ($oldStock === false) {
            kasirku_error('Varian tidak ditemukan.', 404, 'VARIANT_NOT_FOUND');
        }
        $pdo->prepare('UPDATE product_variants SET stok = ?, updated_at_ms = ? WHERE store_id = ? AND id = ?')
            ->execute([$newStock, kasirku_now_ms(), $storeId, $variantId]);
        kasirku_v2_audit($pdo, $storeId, $actorId, $actorRole, 'product_variants', $variantId, 'ADJUST_STOCK', $reason,
            ['stok' => (int)$oldStock], ['stok' => $newStock]);
        kasirku_json_response(['ok' => true, 'variant_id' => $variantId, 'stok' => $newStock]);
    }

    // --- 6. Reservasi Lengkap & Konversi ke Menu Pesanan ---
    if ($method === 'GET' && $route === '/reservations') {
        $statusFilter = strtoupper(trim((string)($_GET['status'] ?? '')));
        $sql = 'SELECT * FROM reservations WHERE store_id = ?';
        $params = [$storeId];
        if ($statusFilter !== '' && $statusFilter !== 'SEMUA') {
            $sql .= ' AND status = ?';
            $params[] = $statusFilter;
        }
        $sql .= ' ORDER BY reserved_for_ms ASC LIMIT 200';
        $stmt = $pdo->prepare($sql);
        $stmt->execute($params);
        kasirku_json_response(['ok' => true, 'reservations' => $stmt->fetchAll(PDO::FETCH_ASSOC) ?: []]);
    }

    if ($method === 'POST' && $route === '/reservations') {
        $id = trim((string)($body['id'] ?? '')) ?: kasirku_v2_uuid('rsv');
        $customerName = substr(trim((string)($body['customer_name'] ?? '')), 0, 150);
        $reservedForMs = (int)($body['reserved_for_ms'] ?? 0);
        if ($customerName === '' || $reservedForMs <= 0) {
            kasirku_error('customer_name dan reserved_for_ms wajib diisi.', 422, 'INVALID_RESERVATION');
        }
        $wa = trim((string)($body['customer_whatsapp'] ?? ''));
        $waNorm = $wa !== '' ? kasirku_normalize_phone_628($wa) : '';
        $status = strtoupper(trim((string)($body['status'] ?? 'PENDING')));
        if (!in_array($status, ['PENDING', 'CONFIRMED', 'CHECKED_IN', 'NO_SHOW', 'CANCELLED'], true)) {
            $status = 'PENDING';
        }
        $nowMs = kasirku_now_ms();
        $pdo->prepare(
            'INSERT INTO reservations
                (id, store_id, table_code, reserved_for_ms, guest_count, customer_name, customer_whatsapp, dp_amount, dp_method, status, notes, created_at_ms, updated_at_ms)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
             ON DUPLICATE KEY UPDATE
                table_code = VALUES(table_code), reserved_for_ms = VALUES(reserved_for_ms), guest_count = VALUES(guest_count),
                customer_name = VALUES(customer_name), customer_whatsapp = VALUES(customer_whatsapp),
                dp_amount = VALUES(dp_amount), dp_method = VALUES(dp_method), status = VALUES(status), notes = VALUES(notes), updated_at_ms = VALUES(updated_at_ms)'
        )->execute([
            $id, $storeId, strtoupper(trim((string)($body['table_code'] ?? ''))),
            $reservedForMs, max(1, (int)($body['guest_count'] ?? 2)),
            $customerName, $waNorm, max(0, (int)($body['dp_amount'] ?? 0)),
            strtoupper(trim((string)($body['dp_method'] ?? 'TUNAI'))),
            $status, trim((string)($body['notes'] ?? '')), $nowMs, $nowMs,
        ]);
        kasirku_json_response(['ok' => true, 'id' => $id, 'status' => $status]);
    }

    if ($method === 'POST' && preg_match('#^/reservations/([a-zA-Z0-9_-]+)/check-in$#', $route, $m)) {
        $resId = $m[1];
        $stmt = $pdo->prepare('SELECT * FROM reservations WHERE store_id = ? AND id = ? LIMIT 1');
        $stmt->execute([$storeId, $resId]);
        $rsv = $stmt->fetch(PDO::FETCH_ASSOC);
        if (!$rsv) {
            kasirku_error('Reservasi tidak ditemukan.', 404, 'RESERVATION_NOT_FOUND');
        }
        if ((string)$rsv['status'] === 'CHECKED_IN' && !empty($rsv['converted_order_id'])) {
            kasirku_error('Reservasi ini sudah dikonversi menjadi pesanan aktif.', 409, 'RESERVATION_ALREADY_CONVERTED');
        }
        if (in_array((string)$rsv['status'], ['CANCELLED', 'NO_SHOW'], true)) {
            kasirku_error('Reservasi yang dibatalkan atau tidak hadir tidak dapat check-in.', 409, 'RESERVATION_CLOSED');
        }
        $orderBody = array_merge($body, [
            'service_mode' => 'DINE_IN',
            'table_code' => (string)$rsv['table_code'],
            'customer_name' => (string)$rsv['customer_name'],
            'customer_whatsapp' => (string)$rsv['customer_whatsapp'],
            'customer_note' => trim('Reservasi #' . $resId . ' • ' . (string)$rsv['notes'] . ' ' . (string)($body['customer_note'] ?? '')),
        ]);
        $orderResp = kasirku_v2_create_order($pdo, $config, $storeId, 'RESERVATION', $orderBody, $actorId, $actorRole);
        $pdo->prepare("UPDATE reservations SET status = 'CHECKED_IN', converted_order_id = ?, updated_at_ms = ? WHERE store_id = ? AND id = ?")
            ->execute([(string)$orderResp['order_id'], kasirku_now_ms(), $storeId, $resId]);
        kasirku_json_response(['ok' => true, 'reservation_id' => $resId, 'order' => $orderResp]);
    }

    // --- 7. Token FCM Perangkat Kasir/Admin ---
    if ($method === 'POST' && $route === '/fcm/token') {
        $deviceId = substr(trim((string)($body['device_id'] ?? '')), 0, 128);
        $fcmToken = substr(trim((string)($body['fcm_token'] ?? '')), 0, 512);
        if ($deviceId === '' || $fcmToken === '') {
            kasirku_error('device_id dan fcm_token wajib diisi.', 422, 'INVALID_FCM_TOKEN');
        }
        $nowMs = kasirku_now_ms();
        $id = kasirku_v2_uuid('fcm');
        $pdo->prepare(
            'INSERT INTO fcm_tokens (id, store_id, user_id, device_id, fcm_token, platform, is_active, last_seen_ms, updated_at_ms)
             VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?)
             ON DUPLICATE KEY UPDATE fcm_token = VALUES(fcm_token), is_active = 1, last_seen_ms = VALUES(last_seen_ms), updated_at_ms = VALUES(updated_at_ms)'
        )->execute([$id, $storeId, $actorId, $deviceId, $fcmToken, 'android', $nowMs, $nowMs]);
        kasirku_json_response(['ok' => true, 'device_id' => $deviceId]);
    }

    if ($method === 'POST' && $route === '/fcm/token/deactivate') {
        $deviceId = substr(trim((string)($body['device_id'] ?? '')), 0, 128);
        if ($deviceId !== '') {
            $pdo->prepare('UPDATE fcm_tokens SET is_active = 0, updated_at_ms = ? WHERE store_id = ? AND user_id = ? AND device_id = ?')
                ->execute([kasirku_now_ms(), $storeId, $actorId, $deviceId]);
        }
        kasirku_json_response(['ok' => true]);
    }

    // --- 8. Feature Flags & Audit Logs (Admin/Owner Only) ---
    if ($method === 'GET' && $route === '/feature-flags') {
        $stmt = $pdo->prepare('SELECT flag_key, is_enabled, note, updated_at_ms FROM feature_flags WHERE store_id = ? ORDER BY flag_key ASC');
        $stmt->execute([$storeId]);
        kasirku_json_response(['ok' => true, 'flags' => $stmt->fetchAll(PDO::FETCH_ASSOC) ?: []]);
    }

    if ($method === 'POST' && $route === '/feature-flags') {
        kasirku_require_admin($authUser);
        $flagKey = preg_replace('/[^a-zA-Z0-9_]/', '', trim((string)($body['flag_key'] ?? ''))) ?? '';
        if ($flagKey === '') {
            kasirku_error('flag_key wajib diisi.', 422, 'INVALID_FLAG_KEY');
        }
        $enabled = !empty($body['is_enabled']) ? 1 : 0;
        $note = substr(trim((string)($body['note'] ?? '')), 0, 255);
        $pdo->prepare(
            'INSERT INTO feature_flags (store_id, flag_key, is_enabled, note, updated_by, updated_at_ms)
             VALUES (?, ?, ?, ?, ?, ?)
             ON DUPLICATE KEY UPDATE is_enabled = VALUES(is_enabled), note = VALUES(note), updated_by = VALUES(updated_by), updated_at_ms = VALUES(updated_at_ms)'
        )->execute([$storeId, $flagKey, $enabled, $note, $actorId, kasirku_now_ms()]);
        kasirku_v2_audit($pdo, $storeId, $actorId, $actorRole, 'feature_flags', $flagKey, 'TOGGLE_FLAG', $note, [], ['is_enabled' => $enabled]);
        kasirku_json_response(['ok' => true, 'flag_key' => $flagKey, 'is_enabled' => $enabled === 1]);
    }

    if ($method === 'GET' && $route === '/audit-logs') {
        kasirku_require_admin($authUser);
        $stmt = $pdo->prepare(
            'SELECT id, actor_user_id, actor_role, entity_type, entity_id, action, reason, ip_addr, created_at_ms
             FROM audit_logs_v2 WHERE store_id = ? ORDER BY created_at_ms DESC LIMIT 200'
        );
        $stmt->execute([$storeId]);
        kasirku_json_response(['ok' => true, 'logs' => $stmt->fetchAll(PDO::FETCH_ASSOC) ?: []]);
    }

    if ($method === 'GET' && $route === '/web-meta') {
        kasirku_json_response(['ok' => true, 'meta' => kasirku_v2_get_web_meta($storeId)]);
    }

    if ($method === 'POST' && $route === '/web-meta') {
        kasirku_require_admin($authUser);
        $prepMinutes = max(5, min(120, (int)($body['prep_minutes'] ?? 15)));
        $ok = kasirku_v2_save_web_meta($storeId, ['prep_minutes' => $prepMinutes]);
        if (!$ok) {
            kasirku_error('Gagal menyimpan pengaturan estimasi waktu siap.', 500, 'WEB_META_SAVE_FAILED');
        }
        kasirku_json_response(['ok' => true, 'prep_minutes' => $prepMinutes]);
    }

    return false;
}
