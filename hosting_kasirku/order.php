<?php
/**
 * Kasir KU — Halaman Publik Menu Web & Self-Order Pelanggan
 * URL:
 *   https://mahika.mitraweb.it/kasirku/order?outlet=<store_id_atau_slug>
 *   https://mahika.mitraweb.it/kasirku/order?outlet=<store_id>&mode=DINE_IN&table=M01
 *   https://mahika.mitraweb.it/kasirku/order?outlet=<store_id>&mode=TAKE_AWAY
 *
 * CATATAN: Tidak mengubah folder v1/ atau api/. Menggunakan konfigurasi bersama config.local.php
 * melalui helper di v2/helpers.php & v2/v2_helpers.php.
 */

declare(strict_types=1);

header('X-Content-Type-Options: nosniff');
header('X-Frame-Options: SAMEORIGIN');
header('Referrer-Policy: strict-origin-when-cross-origin');

require_once __DIR__ . '/v2/helpers.php';
require_once __DIR__ . '/v2/v2_helpers.php';
require_once __DIR__ . '/v2/v2_routes.php';

function ku_e(string $s): string
{
    return htmlspecialchars($s, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8');
}

function ku_slug(string $s): string
{
    $slug = strtolower(trim($s));
    $slug = (string)preg_replace('/[^a-z0-9]+/', '-', $slug);
    return trim($slug, '-');
}

function ku_https_url(string $url): string
{
    $u = trim($url);
    return (stripos($u, 'https://') === 0) ? $u : '';
}

function ku_resolve_store(PDO $pdo, string $outletParam, array &$diag = []): ?array
{
    $needle = trim($outletParam);
    $needleLower = strtolower($needle);
    $needleSlug = ku_slug($needle);
    $genericAliases = ['', 'outlet', 'kasir-ku', 'warung-kasir-ku', 'store_id', 'store_id_atau_slug'];
    $isGeneric = in_array($needleSlug, $genericAliases, true) || str_contains($needleLower, '<');

    // 1. Jika parameter kosong atau masih placeholder/default dan hanya ada 1 toko unik, buka otomatis
    if ($isGeneric) {
        $stmt = $pdo->query('SELECT * FROM store_settings ORDER BY updated_at_ms DESC LIMIT 50');
        $rows = $stmt ? ($stmt->fetchAll(PDO::FETCH_ASSOC) ?: []) : [];
        $uniqueStoreRows = [];
        foreach ($rows as $r) {
            $sid = trim((string)($r['store_id'] ?? ''));
            if ($sid !== '' && !isset($uniqueStoreRows[$sid])) {
                $uniqueStoreRows[$sid] = $r;
            }
        }
        $diag['store_count'] = count($uniqueStoreRows);
        if (count($uniqueStoreRows) === 1) {
            return reset($uniqueStoreRows);
        }
        if (count($uniqueStoreRows) === 0) {
            // Fallback jika store_settings belum tersinkron, cek tabel users (1 store_id unik)
            try {
                $uAll = $pdo->query("SELECT store_id, nama, no_telepon FROM users WHERE store_id IS NOT NULL AND TRIM(store_id) <> '' LIMIT 50");
                $uRows = $uAll ? ($uAll->fetchAll(PDO::FETCH_ASSOC) ?: []) : [];
                $uniqueUsers = [];
                foreach ($uRows as $ur) {
                    $sid = trim((string)($ur['store_id'] ?? ''));
                    if ($sid !== '' && !isset($uniqueUsers[$sid])) {
                        $uniqueUsers[$sid] = $ur;
                    }
                }
                if (count($uniqueUsers) > 0) {
                    $diag['store_count'] = count($uniqueUsers);
                }
                if (count($uniqueUsers) === 1) {
                    $only = reset($uniqueUsers);
                    return [
                        'store_id' => (string)$only['store_id'],
                        'nama_warung' => trim((string)($only['nama'] ?? '')) ?: 'Kasir KU',
                        'alamat' => '',
                        'no_telepon' => (string)($only['no_telepon'] ?? ''),
                        'logo_url' => '',
                    ];
                }
            } catch (Throwable $ignore) {
                // Lewati jika tabel users tidak dapat dibaca
            }
            // Fallback jika users kosong, cek tabel products (1 store_id unik)
            try {
                $pAll = $pdo->query("SELECT DISTINCT store_id FROM products WHERE store_id IS NOT NULL AND TRIM(store_id) <> '' LIMIT 10");
                $pRows = $pAll ? ($pAll->fetchAll(PDO::FETCH_ASSOC) ?: []) : [];
                if (count($pRows) > 0) {
                    $diag['store_count'] = count($pRows);
                }
                if (count($pRows) === 1 && !empty($pRows[0]['store_id'])) {
                    return [
                        'store_id' => trim((string)$pRows[0]['store_id']),
                        'nama_warung' => 'Kasir KU',
                        'alamat' => '',
                        'no_telepon' => '',
                        'logo_url' => '',
                    ];
                }
            } catch (Throwable $ignore) {
                // Lewati jika tabel products tidak dapat dibaca
            }
        }
        if ($needle === '' || str_contains($needleLower, '<')) {
            return null;
        }
    }

    // 2. Cocokkan persis berdasarkan store_id (tidak peka huruf besar/kecil)
    $stmt = $pdo->prepare('SELECT * FROM store_settings WHERE LOWER(TRIM(store_id)) = LOWER(?) LIMIT 1');
    $stmt->execute([$needle]);
    $row = $stmt->fetch(PDO::FETCH_ASSOC);
    if ($row) {
        return $row;
    }

    // 3. Cek jika store_id ada di tabel users tapi baris store_settings belum tersinkron
    try {
        $uStmt = $pdo->prepare('SELECT store_id, nama, no_telepon FROM users WHERE LOWER(TRIM(store_id)) = LOWER(?) LIMIT 1');
        $uStmt->execute([$needle]);
        $uRow = $uStmt->fetch(PDO::FETCH_ASSOC);
        if ($uRow && !empty($uRow['store_id'])) {
            return [
                'store_id' => (string)$uRow['store_id'],
                'nama_warung' => trim((string)($uRow['nama'] ?? '')) ?: 'Kasir KU',
                'alamat' => '',
                'no_telepon' => (string)($uRow['no_telepon'] ?? ''),
                'logo_url' => '',
            ];
        }
    } catch (Throwable $ignore) {
        // Lewati jika tabel users tidak dapat dibaca
    }

    // 4. Cocokkan berdasarkan slug nama_warung (exact match, atau partial match jika unik 1 toko)
    if ($needleSlug !== '') {
        $all = $pdo->query('SELECT * FROM store_settings ORDER BY updated_at_ms DESC LIMIT 200');
        $rows = $all ? ($all->fetchAll(PDO::FETCH_ASSOC) ?: []) : [];
        $uniqueIds = [];
        $partialMatches = [];
        foreach ($rows as $cand) {
            $sid = trim((string)($cand['store_id'] ?? ''));
            if ($sid !== '') {
                $uniqueIds[$sid] = true;
            }
            $candSlug = ku_slug((string)($cand['nama_warung'] ?? ''));
            $candIdSlug = ku_slug($sid);
            if ($candSlug !== '' && $candSlug === $needleSlug) {
                return $cand;
            }
            if ($candIdSlug !== '' && $candIdSlug === $needleSlug) {
                return $cand;
            }
            if ($candSlug !== '' && strlen($needleSlug) >= 4 && (str_contains($candSlug, $needleSlug) || str_contains($needleSlug, $candSlug))) {
                $partialMatches[$sid] = $cand;
            }
        }
        if (!isset($diag['store_count'])) {
            $diag['store_count'] = count($uniqueIds);
        }
        if (count($partialMatches) === 1) {
            return reset($partialMatches);
        }
    }

    return null;
}

try {
    $config = kasirku_load_config(__DIR__ . '/v2');
    $pdo = kasirku_connect_pdo($config);
} catch (Throwable $e) {
    http_response_code(503);
    header('Content-Type: text/html; charset=utf-8');
    echo '<!DOCTYPE html><html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Menu Web — Sedang Disiapkan</title></head><body style="font-family:system-ui,sans-serif;background:#F8FAFC;color:#0F172A;padding:32px;text-align:center;"><h2>Menu Web Sedang Disiapkan</h2><p style="color:#475569;">Silakan coba beberapa saat lagi atau hubungi kasir toko.</p></body></html>';
    exit;
}

$outletParam = trim((string)($_GET['outlet'] ?? $_GET['store'] ?? $_GET['id'] ?? $_POST['outlet'] ?? ''));
$storeDiag = [];
$store = ku_resolve_store($pdo, $outletParam, $storeDiag);

// Endpoint JSON internal untuk kirim pesanan pelanggan tanpa bergantung pada route /api (v1 vs v2)
if (strtoupper((string)($_SERVER['REQUEST_METHOD'] ?? 'GET')) === 'POST' && ((string)($_GET['action'] ?? '')) === 'create_order') {
    header('Content-Type: application/json; charset=utf-8');
    $body = kasirku_get_json_body();
    $postOutlet = trim((string)($body['outlet'] ?? $outletParam));
    $targetStore = ku_resolve_store($pdo, $postOutlet);
    if (!$targetStore) {
        kasirku_error('Toko / outlet tidak ditemukan.', 404, 'OUTLET_NOT_FOUND');
    }
    $resolvedStoreId = (string)$targetStore['store_id'];
    $body['outlet'] = $resolvedStoreId;

    // Pastikan tabel v2 tersedia sebelum memproses pesanan
    try {
        $pdo->query('SELECT 1 FROM orders LIMIT 1');
    } catch (Throwable $e) {
        kasirku_error('Fitur pesanan online belum aktif. Pemilik toko perlu mengimpor schema_v2.sql di hosting.', 503, 'V2_SCHEMA_REQUIRED');
    }

    if (!kasirku_v2_flag_enabled($pdo, $resolvedStoreId, 'self_order_enabled', true)) {
        kasirku_error('Pemesanan mandiri sedang dinonaktifkan sementara oleh toko.', 403, 'FEATURE_DISABLED');
    }

    $source = 'WEB_SELF_ORDER';
    $tableCode = strtoupper(trim((string)($body['table_code'] ?? '')));
    $serviceMode = strtoupper(trim((string)($body['service_mode'] ?? 'TAKE_AWAY')));
    if ($serviceMode === 'DINE_IN' && $tableCode !== '') {
        $sig = trim((string)($body['sig'] ?? ''));
        $ver = (int)($body['v'] ?? 0);
        if ($sig !== '' && $ver > 0) {
            try {
                $tStmt = $pdo->prepare('SELECT token_version, is_active FROM outlet_tables WHERE store_id = ? AND table_code = ? LIMIT 1');
                $tStmt->execute([$resolvedStoreId, $tableCode]);
                $tableRow = $tStmt->fetch(PDO::FETCH_ASSOC);
                if ($tableRow && ((int)$tableRow['is_active']) === 1 && $ver === (int)$tableRow['token_version'] && kasirku_v2_verify_table_signature($resolvedStoreId, $tableCode, $ver, $sig, $config)) {
                    $source = 'QR_MEJA';
                }
            } catch (Throwable $ignore) {
                $source = 'WEB_SELF_ORDER';
            }
        }
    }

    $resp = kasirku_v2_create_order($pdo, $config, $resolvedStoreId, $source, $body, '', 'CUSTOMER');
    kasirku_json_response($resp, 201);
}

header('Content-Type: text/html; charset=utf-8');

if (!$store) {
    http_response_code(404);
    $storeCount = (int)($storeDiag['store_count'] ?? -1);
    $serverHint = $storeCount === 0
        ? 'Belum ada toko yang tersinkron ke server ini. Silakan login & sinkronisasi data dari aplikasi Kasir KU terlebih dahulu.'
        : ($storeCount > 1
            ? 'Server memiliki ' . $storeCount . ' toko terdaftar. Gunakan tautan / QR Code terbaru langsung dari menu Atur Produk Menu Web di aplikasi Kasir KU.'
            : 'Gunakan tautan / QR Code terbaru dari menu Atur Produk Menu Web di aplikasi Kasir KU.');
    $reqLabel = $outletParam !== '' ? ('Parameter yang dicari: <strong>' . ku_e($outletParam) . '</strong>') : 'Parameter <code>outlet</code> belum diisi.';
    echo '<!DOCTYPE html><html lang="id"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Outlet Tidak Ditemukan</title><style>body{font-family:system-ui,sans-serif;background:#F8FAFC;color:#0F172A;margin:0;padding:24px;display:flex;align-items:center;justify-content:center;min-height:100vh;box-sizing:border-box;}.box{max-width:440px;width:100%;background:#fff;border:1px solid #E2E8F0;border-radius:18px;padding:26px;text-align:center;box-shadow:0 10px 30px rgba(15,23,42,.06);}h1{font-size:20px;margin:0 0 8px;}p{color:#475569;font-size:13.5px;line-height:1.5;margin:0 0 12px;}.hint{background:#F1F5F9;border-radius:10px;padding:10px 12px;font-size:12.5px;color:#334155;margin-bottom:12px;}form{display:flex;gap:8px;margin-top:6px;}input{flex:1;min-width:0;border:1px solid #CBD5E1;border-radius:10px;padding:10px 12px;font-size:13.5px;}button{border:none;background:#1D4ED8;color:#fff;border-radius:10px;padding:10px 14px;font-weight:700;cursor:pointer;}</style></head><body><div class="box"><h1>Menu Outlet Tidak Ditemukan</h1><p>' . ku_e($serverHint) . '</p><div class="hint">' . $reqLabel . '</div><p style="font-size:12.5px;">Atau masukkan <strong>ID Toko (STR-...)</strong> secara manual:</p><form method="get" action="order"><input type="text" name="outlet" value="' . ku_e(str_contains(strtolower($outletParam), '<') ? '' : $outletParam) . '" placeholder="Contoh: STR-XXXXXX" required /><button type="submit">Buka Menu</button></form></div></body></html>';
    exit;
}

$storeId = (string)$store['store_id'];
$storeName = trim((string)($store['nama_warung'] ?? 'Kasir KU')) ?: 'Kasir KU';
$address = trim((string)($store['alamat'] ?? ''));
$phone = trim((string)($store['no_telepon'] ?? ''));
$logoUrl = ku_https_url((string)($store['logo_url'] ?? ''));

$reqMode = strtoupper(trim((string)($_GET['mode'] ?? '')));
$reqTable = strtoupper(trim((string)($_GET['table'] ?? '')));
$reqV = (int)($_GET['v'] ?? 0);
$reqSig = trim((string)($_GET['sig'] ?? ''));
$initialMode = ($reqMode === 'TAKE_AWAY') ? 'TAKE_AWAY' : (($reqMode === 'DINE_IN' || $reqTable !== '') ? 'DINE_IN' : 'DINE_IN');

$productsStmt = $pdo->prepare(
    'SELECT id, nama_produk, kategori, harga_jual, stok, satuan, foto_url
     FROM products
     WHERE store_id = ?
     ORDER BY kategori ASC, nama_produk ASC'
);
$productsStmt->execute([$storeId]);
$productRows = $productsStmt->fetchAll(PDO::FETCH_ASSOC) ?: [];

$categories = ['Semua'];
$productItems = [];
foreach ($productRows as $row) {
    $cat = trim((string)($row['kategori'] ?? '')) ?: 'Menu Lainnya';
    if (!in_array($cat, $categories, true)) {
        $categories[] = $cat;
    }
    $name = trim((string)($row['nama_produk'] ?? 'Produk'));
    $words = array_values(array_filter(preg_split('/\s+/', $name) ?: [], fn($w) => $w !== ''));
    $initials = count($words) === 1
        ? strtoupper(substr($words[0], 0, 2))
        : strtoupper(substr($words[0] ?? 'K', 0, 1) . substr($words[1] ?? 'U', 0, 1));
    $stok = (int)($row['stok'] ?? 0);
    $isUnlimited = ($stok < 0 || $stok >= 999999);
    $productItems[] = [
        'id' => (string)$row['id'],
        'name' => $name,
        'cat' => $cat,
        'price' => (int)($row['harga_jual'] ?? 0),
        'unit' => trim((string)($row['satuan'] ?? 'pcs')) ?: 'pcs',
        'soldOut' => (!$isUnlimited && $stok <= 0),
        'img' => ku_https_url((string)($row['foto_url'] ?? '')),
        'initials' => $initials !== '' ? $initials : 'KU',
    ];
}

// Cek apakah tabel pembayaran v2 & ordering v2 sudah siap
$selfOrderReady = false;
$paymentMethods = [['method_type' => 'TUNAI', 'label' => 'Bayar di Kasir (Tunai)']];
try {
    $pdo->query('SELECT 1 FROM orders LIMIT 1');
    $selfOrderReady = kasirku_v2_flag_enabled($pdo, $storeId, 'self_order_enabled', true);
    $pmStmt = $pdo->prepare(
        'SELECT id, method_type, label, bank_name, account_number, account_holder, qris_image_url, instructions
         FROM payment_methods_config
         WHERE store_id = ? AND is_active = 1
         ORDER BY sort_order ASC'
    );
    $pmStmt->execute([$storeId]);
    foreach ($pmStmt->fetchAll(PDO::FETCH_ASSOC) ?: [] as $pm) {
        $paymentMethods[] = [
            'id' => (string)($pm['id'] ?? ''),
            'method_type' => (string)($pm['method_type'] ?? 'TUNAI'),
            'label' => (string)($pm['label'] ?? $pm['method_type']),
            'bank_name' => (string)($pm['bank_name'] ?? ''),
            'account_number' => (string)($pm['account_number'] ?? ''),
            'account_holder' => (string)($pm['account_holder'] ?? ''),
            'qris_image_url' => ku_https_url((string)($pm['qris_image_url'] ?? '')),
            'instructions' => (string)($pm['instructions'] ?? ''),
        ];
    }
} catch (Throwable $ignore) {
    $selfOrderReady = false;
}

$jsonFlags = JSON_HEX_TAG | JSON_HEX_AMP | JSON_HEX_APOS | JSON_HEX_QUOT | JSON_UNESCAPED_UNICODE;
$safeProductsJson = json_encode($productItems, $jsonFlags) ?: '[]';
$safeCatsJson = json_encode($categories, $jsonFlags) ?: '["Semua"]';
$safePaymentsJson = json_encode($paymentMethods, $jsonFlags) ?: '[]';
$safeConfigJson = json_encode([
    'outlet' => $storeId,
    'initialMode' => $initialMode,
    'tableCode' => $reqTable,
    'v' => $reqV,
    'sig' => $reqSig,
    'selfOrderReady' => $selfOrderReady,
], $jsonFlags) ?: '{}';

$waDigits = preg_replace('/[^0-9]/', '', $phone) ?: '';
if (str_starts_with($waDigits, '0')) {
    $waDigits = '62' . substr($waDigits, 1);
}
?>
<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title><?= ku_e($storeName) ?> — Menu Web</title>
<style>
  :root {
    --bg: #F8F7F4;
    --surface: #FFFFFF;
    --surface-alt: #F1EFEA;
    --ink: #111827;
    --muted: #64748B;
    --accent: #1D4ED8;
    --accent-dark: #1E3A8A;
    --accent-ink: #FFFFFF;
    --border: #E2E0DA;
    --danger: #B91C1C;
    --success: #15803D;
  }
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body {
    margin: 0; padding: 0;
    background: var(--bg); color: var(--ink);
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
    line-height: 1.45;
  }
  .shell { max-width: 1040px; margin: 0 auto; min-height: 100vh; padding-bottom: 40px; }
  .hero {
    background: var(--surface);
    border-bottom: 1px solid var(--border);
    padding: 22px 20px 18px;
  }
  .hero-top { display: flex; align-items: center; gap: 14px; }
  .store-logo {
    width: 52px; height: 52px; border-radius: 14px; object-fit: cover;
    border: 1px solid var(--border); background: var(--surface-alt); flex: 0 0 52px;
  }
  .eyebrow {
    font-size: 11px; font-weight: 700; letter-spacing: .08em;
    text-transform: uppercase; color: var(--accent); margin-bottom: 2px;
  }
  h1 { margin: 0; font-size: 24px; line-height: 1.2; color: var(--ink); }
  .meta-row { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 10px; font-size: 12px; color: var(--muted); }
  .meta-pill { background: var(--surface-alt); border: 1px solid var(--border); padding: 4px 10px; border-radius: 999px; }
  .mode-row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin-top: 14px; }
  .mode-switch {
    display: inline-flex; flex-wrap: wrap; gap: 4px;
    background: var(--surface-alt); border: 1px solid var(--border);
    border-radius: 999px; padding: 4px;
  }
  .mode-btn {
    border: none; background: transparent; color: var(--muted);
    font-size: 13px; font-weight: 600; padding: 8px 14px;
    border-radius: 999px; cursor: pointer; white-space: nowrap;
  }
  .mode-btn.active { background: var(--accent); color: var(--accent-ink); }
  .header-cart-btn {
    display: inline-flex; align-items: center; gap: 6px;
    border: 1.5px solid var(--accent); background: var(--surface); color: var(--accent);
    font-size: 13px; font-weight: 700; padding: 8px 14px; border-radius: 999px;
    cursor: pointer; white-space: nowrap;
  }
  .header-cart-btn.has-items { background: var(--accent); color: var(--accent-ink); }
  .cart-badge {
    min-width: 20px; height: 20px; padding: 0 6px; border-radius: 999px;
    display: inline-flex; align-items: center; justify-content: center;
    background: rgba(255,255,255,.24); font-size: 11px; font-weight: 800;
  }
  .header-cart-btn:not(.has-items) .cart-badge { background: var(--surface-alt); color: var(--accent); }
  .inline-cart {
    display: none; margin: 14px 20px 0; background: var(--surface);
    border: 1.5px solid var(--accent); border-radius: 18px; padding: 16px;
    box-shadow: 0 10px 28px rgba(15,23,42,.08);
  }
  .inline-cart.show { display: block; }
  .cart-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
  .cart-head h3 { margin: 0; font-size: 18px; }
  .cart-sub { font-size: 12.5px; color: var(--muted); margin: 4px 0 10px; }
  .cart-row { display: flex; justify-content: space-between; align-items: center; gap: 10px; padding: 9px 0; border-bottom: 1px solid var(--border); }
  .cart-total { display: flex; justify-content: space-between; align-items: center; padding: 12px 0; font-size: 16px; font-weight: 800; }
  .field { width: 100%; border: 1px solid var(--border); border-radius: 10px; padding: 10px 12px; font-size: 13.5px; margin-bottom: 8px; background: var(--surface); color: var(--ink); }
  .btn-primary {
    border: none; background: var(--accent); color: var(--accent-ink);
    border-radius: 12px; padding: 11px 16px; font-size: 13.5px; font-weight: 700; cursor: pointer;
  }
  .btn-primary:disabled { opacity: .55; cursor: not-allowed; }
  .btn-outline {
    border: 1px solid var(--border); background: var(--surface-alt); color: var(--ink);
    border-radius: 10px; padding: 8px 12px; font-size: 12.5px; font-weight: 600; cursor: pointer;
  }
  .toolbar {
    position: sticky; top: 0; z-index: 20; background: var(--bg);
    padding: 12px 20px 10px; border-bottom: 1px solid var(--border);
  }
  .search-input {
    width: 100%; border: 1px solid var(--border); border-radius: 12px;
    padding: 11px 14px; font-size: 14px; background: var(--surface); margin-bottom: 10px; outline: none;
  }
  .cats { display: flex; gap: 8px; overflow-x: auto; scrollbar-width: none; }
  .cats::-webkit-scrollbar { display: none; }
  .cat-pill {
    flex: 0 0 auto; border: 1px solid var(--border); background: var(--surface); color: var(--muted);
    font-size: 12.5px; font-weight: 600; padding: 7px 14px; border-radius: 999px; cursor: pointer;
  }
  .cat-pill.active { background: var(--accent); color: var(--accent-ink); border-color: var(--accent); }
  .count-line { padding: 14px 20px 6px; font-size: 12px; font-weight: 600; color: var(--muted); text-transform: uppercase; letter-spacing: .04em; }
  .grid { display: grid; grid-template-columns: 1fr; gap: 12px; padding: 6px 20px 20px; }
  @media (min-width: 680px) { .grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
  @media (min-width: 1000px) { .grid { grid-template-columns: repeat(3, minmax(0, 1fr)); } }
  .card {
    display: flex; gap: 12px; background: var(--surface); border: 1px solid var(--border);
    border-radius: 16px; padding: 12px;
  }
  .card.sold { opacity: .6; }
  .thumb {
    width: 82px; height: 82px; flex: 0 0 82px; border-radius: 12px; overflow: hidden;
    background: #DBEAFE; color: var(--accent-dark); border: 1px solid var(--border);
    display: flex; align-items: center; justify-content: center; text-align: center;
    padding: 6px; font-weight: 800; font-size: 20px; line-height: 1.15; word-break: break-word;
  }
  .thumb.text-name { font-size: 11px; }
  .thumb img { width: 100%; height: 100%; object-fit: cover; }
  .body { flex: 1; min-width: 0; display: flex; flex-direction: column; justify-content: space-between; }
  .name { margin: 0; font-size: 14.5px; font-weight: 700; color: var(--ink); line-height: 1.25; }
  .price { font-size: 14.5px; font-weight: 800; color: var(--accent); }
  .unit { font-size: 11.5px; color: var(--muted); }
  .footer { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-top: 10px; }
  .add-btn {
    border: none; background: var(--accent); color: var(--accent-ink);
    border-radius: 10px; padding: 8px 12px; font-size: 12.5px; font-weight: 700; cursor: pointer;
  }
  .add-btn:disabled { background: var(--surface-alt); color: var(--muted); cursor: not-allowed; }
  .qty-box { display: inline-flex; align-items: center; gap: 6px; background: var(--surface-alt); border: 1px solid var(--border); border-radius: 10px; padding: 3px; }
  .qty-btn { width: 28px; height: 28px; border: none; border-radius: 8px; background: var(--surface); font-size: 15px; font-weight: 700; cursor: pointer; }
  .msg { padding: 10px 12px; border-radius: 10px; font-size: 13px; margin-top: 10px; }
  .msg.ok { background: #DCFCE7; color: var(--success); border: 1px solid #86EFAC; }
  .msg.err { background: #FEE2E2; color: var(--danger); border: 1px solid #FCA5A5; }
  .empty { text-align: center; padding: 40px 20px; color: var(--muted); background: var(--surface); border: 1px dashed var(--border); border-radius: 16px; margin: 10px 20px; }
</style>
</head>
<body>
<div class="shell">
  <header class="hero">
    <div class="hero-top">
      <?php if ($logoUrl !== ''): ?>
        <img class="store-logo" src="<?= ku_e($logoUrl) ?>" alt="Logo <?= ku_e($storeName) ?>" />
      <?php endif; ?>
      <div>
        <div class="eyebrow">Menu Digital • Kasir KU</div>
        <h1><?= ku_e($storeName) ?></h1>
      </div>
    </div>
    <div class="meta-row">
      <?php if ($address !== ''): ?><span class="meta-pill"><?= ku_e($address) ?></span><?php endif; ?>
      <?php if ($phone !== ''): ?><span class="meta-pill"><?= ku_e($phone) ?></span><?php endif; ?>
      <?php if ($reqTable !== ''): ?><span class="meta-pill">Meja <?= ku_e($reqTable) ?></span><?php endif; ?>
    </div>
    <div class="mode-row">
      <div class="mode-switch">
        <button class="mode-btn<?= $initialMode === 'DINE_IN' ? ' active' : '' ?>" data-mode="DINE_IN" type="button">Makan di Tempat</button>
        <button class="mode-btn<?= $initialMode === 'TAKE_AWAY' ? ' active' : '' ?>" data-mode="TAKE_AWAY" type="button">Take Away</button>
      </div>
      <button id="headerCartBtn" class="header-cart-btn" type="button">
        <span>Keranjang</span>
        <span id="headerCartBadge" class="cart-badge">0</span>
      </button>
    </div>
  </header>

  <section id="inlineCartPanel" class="inline-cart" aria-live="polite">
    <div class="cart-head">
      <h3>Keranjang &amp; Rincian Pesanan</h3>
      <button id="closeCartBtn" class="btn-outline" type="button">Tutup</button>
    </div>
    <div id="cartModeLabel" class="cart-sub"></div>
    <div id="cartItemsList"></div>
    <div class="cart-total">
      <span>Estimasi Total</span>
      <span id="cartTotalVal">Rp 0</span>
    </div>

    <?php if ($selfOrderReady): ?>
      <div style="border-top:1px solid var(--border);padding-top:12px;">
        <input id="custName" class="field" type="text" placeholder="Nama Pemesan (wajib)" maxlength="120" />
        <input id="custWa" class="field" type="tel" placeholder="No. WhatsApp (opsional, mis. 0812...)" maxlength="20" />
        <input id="custNote" class="field" type="text" placeholder="Catatan pesanan (opsional)" maxlength="300" />
        <select id="payMethod" class="field" aria-label="Metode Pembayaran"></select>
        <div id="payInfo" style="font-size:12px;color:var(--muted);margin-bottom:8px;"></div>
        <div style="display:flex;gap:8px;flex-wrap:wrap;">
          <button id="clearCartBtn" class="btn-outline" type="button">Kosongkan</button>
          <button id="submitOrderBtn" class="btn-primary" style="flex:1;" type="button">Kirim Pesanan</button>
        </div>
      </div>
    <?php else: ?>
      <div style="display:flex;gap:8px;flex-wrap:wrap;">
        <button id="clearCartBtn" class="btn-outline" type="button">Kosongkan</button>
        <?php if ($waDigits !== ''): ?>
          <button id="orderWaBtn" class="btn-primary" style="flex:1;" type="button">Kirim via WhatsApp</button>
        <?php endif; ?>
      </div>
    <?php endif; ?>
    <div id="orderMsg"></div>
  </section>

  <div class="toolbar">
    <input id="searchInput" class="search-input" type="search" placeholder="Cari menu..." />
    <div id="catBar" class="cats"></div>
  </div>

  <div id="countLine" class="count-line"></div>
  <div id="menuGrid" class="grid"></div>
  <div id="emptyBox" class="empty" style="display:none;">Belum ada produk yang tersedia.</div>
</div>

<script>
(function(){
  var PRODUCTS = <?= $safeProductsJson ?>;
  var CATS = <?= $safeCatsJson ?>;
  var PAYMENTS = <?= $safePaymentsJson ?>;
  var CFG = <?= $safeConfigJson ?>;
  var WA_TOKO = <?= json_encode($waDigits, $jsonFlags) ?>;
  var STORE_NAME = <?= json_encode($storeName, $jsonFlags) ?>;

  var activeCat = "Semua";
  var searchQuery = "";
  var serviceMode = CFG.initialMode || "DINE_IN";
  var cart = {};
  var cartOpen = false;

  function rupiah(n){
    var num = Math.max(0, Math.round(Number(n) || 0));
    return "Rp " + num.toString().replace(/\B(?=(\d{3})+(?!\d))/g, ".");
  }
  function el(tag, cls, text){
    var node = document.createElement(tag);
    if (cls) node.className = cls;
    if (typeof text === "string") node.textContent = text;
    return node;
  }
  function modeLabel(){
    if (serviceMode === "DINE_IN") return CFG.tableCode ? ("Makan di Tempat (Meja " + CFG.tableCode + ")") : "Makan di Tempat";
    return "Take Away";
  }

  function renderCats(){
    var bar = document.getElementById("catBar");
    bar.innerHTML = "";
    CATS.forEach(function(cat){
      var b = el("button", "cat-pill" + (activeCat === cat ? " active" : ""), cat);
      b.type = "button";
      b.addEventListener("click", function(){ activeCat = cat; renderCats(); renderGrid(); });
      bar.appendChild(b);
    });
  }

  function renderGrid(){
    var grid = document.getElementById("menuGrid");
    var empty = document.getElementById("emptyBox");
    grid.innerHTML = "";
    var q = searchQuery.trim().toLowerCase();
    var filtered = PRODUCTS.filter(function(p){
      return (activeCat === "Semua" || p.cat === activeCat) && (!q || p.name.toLowerCase().indexOf(q) >= 0);
    });
    document.getElementById("countLine").textContent = filtered.length + " Menu • " + modeLabel();
    empty.style.display = filtered.length ? "none" : "block";

    filtered.forEach(function(item){
      var card = el("article", "card" + (item.soldOut ? " sold" : ""));
      var thumb = el("div", "thumb");
      function fallbackText(){
        thumb.innerHTML = "";
        if (item.name && item.name.length <= 22){
          thumb.classList.add("text-name");
          thumb.textContent = item.name;
        } else {
          thumb.classList.remove("text-name");
          thumb.textContent = item.initials;
        }
      }
      if (item.img && item.img.indexOf("https://") === 0){
        var img = document.createElement("img");
        img.src = item.img;
        img.alt = item.name;
        img.onerror = fallbackText;
        thumb.appendChild(img);
      } else {
        fallbackText();
      }
      card.appendChild(thumb);

      var body = el("div", "body");
      body.appendChild(el("h2", "name", item.name));
      var footer = el("div", "footer");
      var pw = el("div");
      pw.appendChild(el("span", "price", rupiah(item.price)));
      pw.appendChild(el("span", "unit", " / " + item.unit));
      footer.appendChild(pw);

      var qty = cart[item.id] || 0;
      if (item.soldOut){
        var off = el("button", "add-btn", "Habis");
        off.disabled = true;
        footer.appendChild(off);
      } else if (qty <= 0){
        var add = el("button", "add-btn", "+ Tambah");
        add.type = "button";
        add.addEventListener("click", function(){ cart[item.id] = 1; renderGrid(); renderCart(); });
        footer.appendChild(add);
      } else {
        var qb = el("div", "qty-box");
        var mi = el("button", "qty-btn", "−"); mi.type = "button";
        mi.addEventListener("click", function(){
          cart[item.id] = Math.max(0, (cart[item.id] || 0) - 1);
          if (!cart[item.id]) delete cart[item.id];
          renderGrid(); renderCart();
        });
        var pl = el("button", "qty-btn", "+"); pl.type = "button";
        pl.addEventListener("click", function(){ cart[item.id] = (cart[item.id] || 0) + 1; renderGrid(); renderCart(); });
        qb.appendChild(mi);
        qb.appendChild(el("span", "", String(qty)));
        qb.appendChild(pl);
        footer.appendChild(qb);
      }
      body.appendChild(footer);
      card.appendChild(body);
      grid.appendChild(card);
    });
  }

  function renderCart(){
    var totalItems = 0, totalPrice = 0;
    var list = document.getElementById("cartItemsList");
    list.innerHTML = "";
    Object.keys(cart).forEach(function(id){
      var prod = PRODUCTS.find(function(p){ return p.id === id; });
      if (!prod) return;
      var qty = cart[id];
      var sub = prod.price * qty;
      totalItems += qty;
      totalPrice += sub;
      var row = el("div", "cart-row");
      var info = el("div");
      info.appendChild(el("div", "", prod.name));
      info.appendChild(el("small", "", rupiah(prod.price) + " × " + qty + " = " + rupiah(sub)));
      info.querySelector("div").style.fontWeight = "700";
      info.querySelector("small").style.color = "#64748B";
      row.appendChild(info);

      var qb = el("div", "qty-box");
      var mi = el("button", "qty-btn", "−"); mi.type = "button";
      mi.addEventListener("click", function(){
        cart[id] = Math.max(0, (cart[id] || 0) - 1);
        if (!cart[id]) delete cart[id];
        renderGrid(); renderCart();
      });
      var pl = el("button", "qty-btn", "+"); pl.type = "button";
      pl.addEventListener("click", function(){ cart[id] = (cart[id] || 0) + 1; renderGrid(); renderCart(); });
      qb.appendChild(mi); qb.appendChild(el("span", "", String(qty))); qb.appendChild(pl);
      row.appendChild(qb);
      list.appendChild(row);
    });
    if (!totalItems){
      list.appendChild(el("div", "cart-sub", "Keranjang masih kosong. Klik '+ Tambah' pada menu di bawah."));
    }
    document.getElementById("headerCartBadge").textContent = String(totalItems);
    document.getElementById("headerCartBtn").classList.toggle("has-items", totalItems > 0);
    document.getElementById("cartModeLabel").textContent = "Layanan: " + modeLabel() + " • " + totalItems + " item";
    document.getElementById("cartTotalVal").textContent = rupiah(totalPrice);
    document.getElementById("inlineCartPanel").classList.toggle("show", cartOpen);
  }

  var paySel = document.getElementById("payMethod");
  if (paySel){
    PAYMENTS.forEach(function(pm, idx){
      var opt = document.createElement("option");
      opt.value = String(idx);
      opt.textContent = pm.label;
      paySel.appendChild(opt);
    });
    paySel.addEventListener("change", function(){
      var pm = PAYMENTS[Number(paySel.value) || 0];
      var info = document.getElementById("payInfo");
      if (!pm || pm.method_type === "TUNAI"){ info.textContent = "Bayar langsung saat pesanan diterima / di kasir."; return; }
      var parts = [];
      if (pm.bank_name) parts.push(pm.bank_name);
      if (pm.account_number) parts.push(pm.account_number);
      if (pm.account_holder) parts.push("a.n. " + pm.account_holder);
      if (pm.instructions) parts.push(pm.instructions);
      info.textContent = parts.join(" • ");
    });
  }

  document.getElementById("searchInput").addEventListener("input", function(e){ searchQuery = e.target.value || ""; renderGrid(); });
  document.querySelectorAll(".mode-btn").forEach(function(b){
    b.addEventListener("click", function(){
      serviceMode = b.getAttribute("data-mode") || "DINE_IN";
      document.querySelectorAll(".mode-btn").forEach(function(x){ x.classList.remove("active"); });
      b.classList.add("active");
      renderGrid(); renderCart();
    });
  });
  document.getElementById("headerCartBtn").addEventListener("click", function(){
    cartOpen = !cartOpen; renderCart();
    if (cartOpen){ document.getElementById("inlineCartPanel").scrollIntoView({behavior:"smooth", block:"start"}); }
  });
  document.getElementById("closeCartBtn").addEventListener("click", function(){ cartOpen = false; renderCart(); });
  document.getElementById("clearCartBtn").addEventListener("click", function(){ cart = {}; renderGrid(); renderCart(); });

  var waBtn = document.getElementById("orderWaBtn");
  if (waBtn){
    waBtn.addEventListener("click", function(){
      var lines = ["Halo " + STORE_NAME + ", saya ingin memesan (" + modeLabel() + "):"];
      var total = 0;
      Object.keys(cart).forEach(function(id){
        var p = PRODUCTS.find(function(x){ return x.id === id; });
        if (!p) return;
        var sub = p.price * cart[id];
        total += sub;
        lines.push("- " + cart[id] + "x " + p.name + " (" + rupiah(sub) + ")");
      });
      if (total <= 0) return;
      lines.push("Total Estimasi: " + rupiah(total));
      window.location.href = "https://wa.me/" + WA_TOKO + "?text=" + encodeURIComponent(lines.join("\n"));
    });
  }

  var submitBtn = document.getElementById("submitOrderBtn");
  if (submitBtn){
    submitBtn.addEventListener("click", function(){
      var msg = document.getElementById("orderMsg");
      msg.innerHTML = "";
      var items = [];
      Object.keys(cart).forEach(function(id){
        if (cart[id] > 0) items.push({ product_id: id, qty: cart[id] });
      });
      if (!items.length){
        msg.appendChild(el("div", "msg err", "Keranjang masih kosong."));
        return;
      }
      var name = (document.getElementById("custName").value || "").trim();
      if (!name){
        msg.appendChild(el("div", "msg err", "Nama pemesan wajib diisi."));
        return;
      }
      var pm = PAYMENTS[Number(paySel.value) || 0] || { method_type: "TUNAI", id: "" };
      submitBtn.disabled = true;
      submitBtn.textContent = "Mengirim...";
      fetch("order.php?action=create_order", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          outlet: CFG.outlet,
          service_mode: serviceMode,
          table_code: serviceMode === "DINE_IN" ? (CFG.tableCode || "") : "",
          v: CFG.v || 0,
          sig: CFG.sig || "",
          customer_name: name,
          customer_whatsapp: (document.getElementById("custWa").value || "").trim(),
          customer_note: (document.getElementById("custNote").value || "").trim(),
          payment_method: pm.method_type || "TUNAI",
          payment_method_id: pm.id || "",
          items: items
        })
      }).then(function(r){ return r.json().then(function(j){ return { ok: r.ok, data: j }; }); })
      .then(function(res){
        if (!res.ok || res.data.ok === false){
          msg.appendChild(el("div", "msg err", (res.data && res.data.message) ? res.data.message : "Gagal mengirim pesanan."));
        } else {
          var qno = (res.data.order && res.data.order.queue_label) ? res.data.order.queue_label : (res.data.queue_label || "");
          msg.appendChild(el("div", "msg ok", "Pesanan berhasil dikirim!" + (qno ? (" Nomor Antrean: " + qno) : "")));
          cart = {};
          renderGrid(); renderCart();
        }
      }).catch(function(){
        msg.appendChild(el("div", "msg err", "Koneksi bermasalah. Silakan coba lagi."));
      }).finally(function(){
        submitBtn.disabled = false;
        submitBtn.textContent = "Kirim Pesanan";
      });
    });
  }

  renderCats();
  renderGrid();
  renderCart();
})();
</script>
</body>
</html>
