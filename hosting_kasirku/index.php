<?php
declare(strict_types=1);

$accept = strtolower((string)($_SERVER['HTTP_ACCEPT'] ?? ''));
if (str_contains($accept, 'application/json')) {
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode([
        'ok' => true,
        'service' => 'kasirku-private-hosting',
        'api_health' => './api/health',
    ], JSON_UNESCAPED_SLASHES);
    exit;
}
?><!DOCTYPE html>
<html lang="id">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Kasir KU — Server API Aktif</title>
  <style>
    body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; background: #f4f6f9; color: #1e293b; display: flex; align-items: center; justify-content: center; min-height: 100vh; margin: 0; }
    .card { background: #fff; padding: 28px 32px; border-radius: 16px; box-shadow: 0 8px 24px rgba(15, 23, 42, .08); max-width: 440px; text-align: center; }
    h1 { font-size: 20px; margin: 0 0 8px; }
    p { font-size: 14px; color: #475569; margin: 0 0 18px; line-height: 1.5; }
    a { display: inline-block; padding: 10px 18px; background: #0f766e; color: #fff; text-decoration: none; border-radius: 10px; font-weight: 600; font-size: 14px; }
  </style>
</head>
<body>
  <div class="card">
    <h1>Server Backend Kasir KU Aktif</h1>
    <p>Direktori ini menyediakan REST API dan penyimpanan gambar untuk aplikasi Android Kasir KU.</p>
    <a href="api/health">Cek Status API (/api/health)</a>
  </div>
</body>
</html>
