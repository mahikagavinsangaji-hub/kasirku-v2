<?php
/**
 * Kasir KU — Handler Sinkronisasi 15 Tabel & Penyesuaian Stok
 * Menggunakan strict allowlist kolom + prepared PDO statements.
 */

declare(strict_types=1);

function kasirku_table_columns_schema(string $table): ?array
{
    $schemas = [
        'users' => [
            'id' => 'string',
            'nama' => 'string',
            'username' => 'string',
            'password' => 'password',
            'role' => 'string',
            'email' => 'email',
            'foto_url' => 'string',
            'no_telepon' => 'string',
            'phone_normalized' => 'string',
            'token_kasir' => 'string',
            'status_akun' => 'string',
            'active_device_phone' => 'string',
            'updated_at_ms' => 'int',
        ],
        'store_settings' => [
            'id' => 'int',
            'nama_warung' => 'string',
            'alamat' => 'string',
            'no_telepon' => 'string',
            'catatan_struk' => 'string',
            'logo_url' => 'string',
            'printer_modul' => 'string',
            'printer_tipe' => 'string',
            'kertas_ukuran' => 'string',
            'tampil_alamat' => 'bool',
            'tampil_telp' => 'bool',
            'service_fee_enabled' => 'bool',
            'service_fee_name' => 'string',
            'service_fee_type' => 'string',
            'service_fee_value' => 'int',
            'tax_enabled' => 'bool',
            'tax_name' => 'string',
            'tax_percent' => 'float',
            'updated_at_ms' => 'int',
        ],
        'products' => [
            'id' => 'string',
            'kode_barcode' => 'string',
            'nama_produk' => 'string',
            'kategori' => 'string',
            'harga_beli' => 'int',
            'harga_jual' => 'int',
            'stok' => 'int',
            'satuan' => 'string',
            'foto_url' => 'string',
            'expired_date' => 'string',
            'updated_at_ms' => 'int',
        ],
        'customers' => [
            'id' => 'string',
            'nama' => 'string',
            'no_telepon' => 'string',
            'alamat' => 'string',
            'catatan' => 'string',
            'total_transaksi' => 'int',
            'total_belanja' => 'int',
            'total_hutang' => 'int',
            'loyalty_points' => 'int',
            'credit_balance' => 'int',
            'tier_override' => 'string',
            'updated_at_ms' => 'int',
        ],
        'transactions' => [
            'id_transaksi' => 'string',
            'tanggal' => 'string',
            'waktu' => 'string',
            'kasir' => 'string',
            'metode_pesanan' => 'string',
            'metode_bayar' => 'string',
            'total_harga' => 'int',
            'bayar' => 'int',
            'kembalian' => 'int',
            'status' => 'string',
            'detail_item_json' => 'string',
            'customer_id' => 'nullable_string',
            'updated_at_ms' => 'int',
        ],
        'cash_flows' => [
            'id_kas' => 'string',
            'tanggal' => 'string',
            'waktu' => 'string',
            'jenis_transaksi' => 'string',
            'metode' => 'string',
            'nominal' => 'int',
            'keterangan' => 'string',
            'input_oleh' => 'string',
            'updated_at_ms' => 'int',
        ],
        'suppliers' => [
            'id' => 'string',
            'nama' => 'string',
            'kontak' => 'string',
            'no_telepon' => 'string',
            'alamat' => 'string',
            'kategori_pasokan' => 'string',
            'catatan' => 'string',
            'updated_at_ms' => 'int',
        ],
        'stock_movements' => [
            'id' => 'string',
            'product_id' => 'string',
            'nama_produk' => 'string',
            'jenis' => 'string',
            'qty_perubahan' => 'int',
            'stok_sebelum' => 'int',
            'stok_sesudah' => 'int',
            'harga_satuan' => 'int',
            'supplier_id' => 'string',
            'supplier_nama' => 'string',
            'no_referensi' => 'string',
            'catatan' => 'string',
            'tanggal' => 'string',
            'waktu' => 'string',
            'petugas' => 'string',
            'updated_at_ms' => 'int',
        ],
        'stock_opname' => [
            'id' => 'string',
            'tanggal' => 'string',
            'waktu' => 'string',
            'product_id' => 'string',
            'nama_produk' => 'string',
            'stok_sistem' => 'int',
            'stok_fisik' => 'int',
            'selisih' => 'int',
            'nilai_selisih' => 'int',
            'catatan' => 'string',
            'petugas' => 'string',
            'updated_at_ms' => 'int',
        ],
        'product_discounts' => [
            'product_id' => 'string',
            'product_name' => 'string',
            'discount_type' => 'string',
            'discount_value' => 'int',
            'active' => 'bool',
            'updated_at_ms' => 'int',
        ],
        'activity_logs' => [
            'id' => 'string',
            'user_id' => 'string',
            'user_name' => 'string',
            'user_role' => 'string',
            'category' => 'string',
            'action_title' => 'string',
            'description' => 'string',
            'tanggal' => 'string',
            'waktu' => 'string',
            'created_at_ms' => 'int',
        ],
        'tutup_kasir' => [
            'id' => 'string',
            'tanggal' => 'string',
            'waktu' => 'string',
            'kasir' => 'string',
            'modal_awal' => 'int',
            'penjualan_tunai' => 'int',
            'penjualan_non_tunai' => 'int',
            'kas_masuk_tunai' => 'int',
            'kas_keluar_tunai' => 'int',
            'kas_seharusnya' => 'int',
            'kas_fisik' => 'int',
            'selisih' => 'int',
            'total_transaksi' => 'int',
            'catatan' => 'string',
            'created_at_ms' => 'int',
        ],
        'promo_vouchers' => [
            'id' => 'string',
            'code' => 'string',
            'name' => 'string',
            'discount_type' => 'string',
            'discount_value' => 'int',
            'min_purchase' => 'int',
            'max_discount' => 'int',
            'quota' => 'int',
            'used_count' => 'int',
            'expiry_date' => 'string',
            'min_tier' => 'string',
            'active' => 'bool',
            'updated_at_ms' => 'int',
        ],
        'sales_returns' => [
            'id' => 'string',
            'transaction_id' => 'string',
            'customer_id' => 'nullable_string',
            'customer_name' => 'string',
            'customer_phone' => 'string',
            'tanggal' => 'string',
            'waktu' => 'string',
            'kasir' => 'string',
            'resolution_mode' => 'string',
            'payment_method' => 'string',
            'alasan' => 'string',
            'catatan' => 'string',
            'returned_items_json' => 'string',
            'exchange_items_json' => 'string',
            'total_return_value' => 'int',
            'total_exchange_value' => 'int',
            'net_adjustment_amount' => 'int',
            'stock_restored_count' => 'int',
            'created_at_ms' => 'int',
            'updated_at_ms' => 'int',
        ],
        'custom_items_history' => [
            'id' => 'string',
            'nama_produk' => 'string',
            'satuan' => 'string',
            'harga_terakhir' => 'int',
            'usage_count' => 'int',
            'last_used_at_ms' => 'int',
        ],
    ];

    return $schemas[$table] ?? null;
}

function kasirku_cast_sync_rows_for_json(string $table, array $rows): array
{
    $schema = kasirku_table_columns_schema($table);
    if ($schema === null) {
        return $rows;
    }
    foreach ($rows as &$row) {
        foreach ($schema as $col => $type) {
            if (!array_key_exists($col, $row)) {
                continue;
            }
            $val = $row[$col];
            $row[$col] = match ($type) {
                'bool' => (bool)(int)$val,
                'int' => (int)$val,
                'float' => (float)$val,
                'nullable_string' => $val === null ? null : (string)$val,
                'password' => '',
                default => (string)$val,
            };
        }
    }
    unset($row);
    return $rows;
}

function kasirku_coerce_db_value(mixed $val, string $type): mixed
{
    return match ($type) {
        'bool' => (filter_var($val, FILTER_VALIDATE_BOOLEAN) || $val === 1 || $val === '1') ? 1 : 0,
        'int' => (int)$val,
        'float' => (float)$val,
        'nullable_string' => ($val === null || $val === '' || $val === 'null') ? null : (string)$val,
        'email' => kasirku_normalize_email((string)$val),
        default => (string)($val ?? ''),
    };
}

function kasirku_handle_sync_get(PDO $pdo, string $table, string $storeId): never
{
    $result = kasirku_fetch_paginated_sync_rows($pdo, $table, 'store_id', $storeId, $_GET);
    if (empty($result['ok'])) {
        kasirku_json_response($result, 404);
    }
    $result['rows'] = kasirku_cast_sync_rows_for_json($table, $result['rows']);
    kasirku_json_response($result, 200);
}

function kasirku_handle_sync_upsert(PDO $pdo, string $table, string $storeId, array $body): never
{
    $spec = kasirku_sync_table_spec($table);
    $schema = kasirku_table_columns_schema($table);
    if ($spec === null || $schema === null) {
        kasirku_error('Tabel sinkronisasi tidak dikenal.', 404, 'UNKNOWN_TABLE');
    }

    $rows = $body['rows'] ?? null;
    if (!is_array($rows)) {
        kasirku_error('Payload harus berisi array "rows".', 422, 'INVALID_PAYLOAD');
    }
    if (count($rows) === 0) {
        kasirku_json_response(['ok' => true, 'upserted' => 0]);
    }
    if (count($rows) > 300) {
        kasirku_error('Maksimal 300 baris per permintaan upsert.', 422, 'BATCH_TOO_LARGE');
    }

    $pkCol = $spec['pk'];
    $tsCol = $spec['ts'];
    $nowMs = kasirku_now_ms();
    $cols = array_merge(['store_id'], array_keys($schema));
    $colSql = implode(', ', array_map(fn($c) => "`{$c}`", $cols));
    $placeholdersSql = implode(', ', array_fill(0, count($cols), '?'));

    $updateAssignments = [];
    foreach ($schema as $col => $type) {
        if ($col === $pkCol) {
            continue;
        }
        if ($table === 'users' && $col === 'password') {
            $updateAssignments[] = "`password` = CASE WHEN VALUES(`password`) <> '' THEN VALUES(`password`) ELSE `password` END";
        } else {
            $updateAssignments[] = "`{$col}` = VALUES(`{$col}`)";
        }
    }
    $sql = sprintf(
        'INSERT INTO `%s` (%s) VALUES (%s) ON DUPLICATE KEY UPDATE %s',
        $table,
        $colSql,
        $placeholdersSql,
        implode(', ', $updateAssignments)
    );
    $stmt = $pdo->prepare($sql);

    $pdo->beginTransaction();
    try {
        $count = 0;
        foreach ($rows as $rawRow) {
            if (!is_array($rawRow)) {
                continue;
            }
            if ($table === 'users') {
                $phone = (string)($rawRow['no_telepon'] ?? '');
                $rawRow['phone_normalized'] = kasirku_normalize_phone_628($phone);
                $rawPwd = (string)($rawRow['password'] ?? '');
                if ($rawPwd !== '' && !str_starts_with($rawPwd, '$2') && !str_starts_with($rawPwd, '$pbkdf2-sha256$')) {
                    $rawRow['password'] = password_hash($rawPwd, PASSWORD_BCRYPT);
                }
            }
            if (!isset($rawRow[$tsCol]) || (int)$rawRow[$tsCol] <= 0) {
                $rawRow[$tsCol] = $nowMs;
            }

            $values = [$storeId];
            foreach ($schema as $col => $type) {
                if ($col === 'password') {
                    $values[] = (string)($rawRow['password'] ?? '');
                } else {
                    $defaultVal = ($col === 'id' && $table === 'store_settings') ? 1 : null;
                    $val = $rawRow[$col] ?? $defaultVal;
                    $values[] = kasirku_coerce_db_value($val, $type);
                }
            }
            $stmt->execute($values);
            $count++;
        }
        $pdo->commit();
        kasirku_json_response(['ok' => true, 'upserted' => $count]);
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        error_log('[kasirku][sync] Upsert failed table=' . $table . ' store=' . $storeId . ': ' . $e->getMessage());
        kasirku_error('Gagal menyimpan sinkronisasi tabel ' . $table . '. Silakan coba lagi.', 500, 'SYNC_UPSERT_ERROR');
    }
}

function kasirku_handle_sync_delete_ids(PDO $pdo, string $table, string $storeId, array $body): never
{
    $spec = kasirku_sync_table_spec($table);
    if ($spec === null) {
        kasirku_error('Tabel sinkronisasi tidak dikenal.', 404, 'UNKNOWN_TABLE');
    }
    $pkCol = $spec['pk'];
    $requestedCol = trim((string)($body['id_column'] ?? $pkCol));
    if ($requestedCol !== $pkCol) {
        kasirku_error('Kolom ID tidak valid untuk tabel ini.', 422, 'INVALID_ID_COLUMN');
    }
    $ids = $body['ids'] ?? [];
    if (!is_array($ids) || count($ids) === 0) {
        kasirku_json_response(['ok' => true, 'deleted' => 0]);
    }

    $cleanIds = array_values(array_unique(array_filter(array_map('strval', $ids), fn($v) => trim($v) !== '')));
    if (count($cleanIds) === 0) {
        kasirku_json_response(['ok' => true, 'deleted' => 0]);
    }

    $placeholders = implode(',', array_fill(0, count($cleanIds), '?'));
    $sql = sprintf('DELETE FROM `%s` WHERE store_id = ? AND `%s` IN (%s)', $table, $pkCol, $placeholders);
    $stmt = $pdo->prepare($sql);
    $stmt->execute(array_merge([$storeId], $cleanIds));
    kasirku_json_response(['ok' => true, 'deleted' => $stmt->rowCount()]);
}

function kasirku_handle_sync_delete_all(PDO $pdo, string $table, string $storeId): never
{
    $spec = kasirku_sync_table_spec($table);
    if ($spec === null) {
        kasirku_error('Tabel sinkronisasi tidak dikenal.', 404, 'UNKNOWN_TABLE');
    }
    $stmt = $pdo->prepare(sprintf('DELETE FROM `%s` WHERE store_id = ?', $table));
    $stmt->execute([$storeId]);
    kasirku_json_response(['ok' => true, 'deleted' => $stmt->rowCount()]);
}

function kasirku_handle_adjust_stock(PDO $pdo, string $storeId, array $body): never
{
    $productId = trim((string)($body['product_id'] ?? ''));
    $delta = (int)($body['delta'] ?? 0);
    if ($productId === '' || $delta === 0) {
        kasirku_error('product_id dan delta wajib diisi.', 422, 'INVALID_STOCK_DELTA');
    }

    $stmt = $pdo->prepare(
        'UPDATE products
         SET stok = CASE WHEN stok < 0 THEN stok ELSE GREATEST(0, stok + ?) END,
             updated_at_ms = ?
         WHERE store_id = ? AND id = ?'
    );
    $stmt->execute([$delta, kasirku_now_ms(), $storeId, $productId]);
    kasirku_json_response(['ok' => true, 'updated' => $stmt->rowCount()]);
}
