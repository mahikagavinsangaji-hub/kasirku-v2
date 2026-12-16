-- ============================================================================
-- KASIR KU — DATABASE SCHEMA UNTUK HOSTING PRIBADI (MySQL 8.0+ / MariaDB 10.6+)
-- Import file ini via phpMyAdmin sebelum menjalankan API.
-- ============================================================================

SET NAMES utf8mb4;
SET time_zone = '+07:00';

-- ----------------------------------------------------------------------------
-- 1. CORE AUTH, STORE & MULTI-TENANT POS ENTITIES (15 Sync Tables)
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS users (
    id                  VARCHAR(64)  NOT NULL,
    store_id            VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    nama                VARCHAR(150) NOT NULL,
    username            VARCHAR(150) NOT NULL,
    password            VARCHAR(255) NOT NULL DEFAULT '',
    role                VARCHAR(32)  NOT NULL DEFAULT 'Kasir',
    email               VARCHAR(190) NOT NULL DEFAULT '',
    foto_url            TEXT         NOT NULL,
    no_telepon          VARCHAR(32)  NOT NULL DEFAULT '',
    phone_normalized    VARCHAR(32)  NOT NULL DEFAULT '',
    token_kasir         VARCHAR(64)  NOT NULL DEFAULT '',
    status_akun         VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',
    active_device_phone VARCHAR(32)  NOT NULL DEFAULT '',
    session_token       VARCHAR(128) NOT NULL DEFAULT '',
    otp_code            VARCHAR(12)  NULL DEFAULT NULL,
    otp_expires_at      DATETIME     NULL DEFAULT NULL,
    is_verified         TINYINT(1)   NOT NULL DEFAULT 1,
    updated_at_ms       BIGINT       NOT NULL DEFAULT 0,
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (store_id, id),
    UNIQUE KEY uq_users_store_username (store_id, username),
    KEY idx_users_id (id),
    KEY idx_users_email (email),
    KEY idx_users_phone_norm (phone_normalized),
    KEY idx_users_token_kasir (token_kasir),
    KEY idx_users_verified (is_verified),
    KEY idx_users_updated (updated_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS auth_otps (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    email         VARCHAR(190) NOT NULL,
    phone_628     VARCHAR(32)  NOT NULL DEFAULT '',
    purpose       VARCHAR(48)  NOT NULL DEFAULT 'register',
    otp_code      VARCHAR(12)  NOT NULL,
    expires_at_ms BIGINT       NOT NULL,
    used_at_ms    BIGINT       NULL,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_auth_otps_lookup (email, otp_code, expires_at_ms),
    KEY idx_auth_otps_phone (phone_628, email, otp_code),
    KEY idx_auth_otps_cleanup (expires_at_ms, used_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS store_settings (
    id                  INT          NOT NULL DEFAULT 1,
    store_id            VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    nama_warung         VARCHAR(150) NOT NULL DEFAULT 'Kasir KU',
    alamat              TEXT         NOT NULL,
    no_telepon          VARCHAR(32)  NOT NULL DEFAULT '',
    catatan_struk       TEXT         NOT NULL,
    logo_url            TEXT         NOT NULL,
    printer_modul       VARCHAR(16)  NOT NULL DEFAULT 'v1',
    printer_tipe        VARCHAR(32)  NOT NULL DEFAULT 'Bluetooth',
    kertas_ukuran       VARCHAR(16)  NOT NULL DEFAULT '58mm',
    tampil_alamat       TINYINT(1)   NOT NULL DEFAULT 1,
    tampil_telp         TINYINT(1)   NOT NULL DEFAULT 1,
    service_fee_enabled TINYINT(1)   NOT NULL DEFAULT 0,
    service_fee_name    VARCHAR(80)  NOT NULL DEFAULT 'Biaya Layanan',
    service_fee_type    VARCHAR(16)  NOT NULL DEFAULT 'NOMINAL',
    service_fee_value   BIGINT       NOT NULL DEFAULT 0,
    tax_enabled         TINYINT(1)   NOT NULL DEFAULT 0,
    tax_name            VARCHAR(80)  NOT NULL DEFAULT 'Pajak',
    tax_percent         DOUBLE       NOT NULL DEFAULT 0,
    updated_at_ms       BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS products (
    id             VARCHAR(64)  NOT NULL,
    store_id       VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    kode_barcode   VARCHAR(80)  NOT NULL DEFAULT '',
    nama_produk    VARCHAR(200) NOT NULL,
    kategori       VARCHAR(100) NOT NULL DEFAULT 'Umum',
    harga_beli     BIGINT       NOT NULL DEFAULT 0,
    harga_jual     BIGINT       NOT NULL DEFAULT 0,
    stok           INT          NOT NULL DEFAULT 0,
    satuan         VARCHAR(32)  NOT NULL DEFAULT 'pcs',
    foto_url       TEXT         NOT NULL,
    expired_date   VARCHAR(32)  NOT NULL DEFAULT '',
    updated_at_ms  BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    KEY idx_products_barcode (store_id, kode_barcode),
    KEY idx_products_updated_id (store_id, updated_at_ms, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS customers (
    id              VARCHAR(64)  NOT NULL,
    store_id        VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    nama            VARCHAR(150) NOT NULL,
    no_telepon      VARCHAR(32)  NOT NULL DEFAULT '',
    alamat          TEXT         NOT NULL,
    catatan         TEXT         NOT NULL,
    total_transaksi INT          NOT NULL DEFAULT 0,
    total_belanja   BIGINT       NOT NULL DEFAULT 0,
    total_hutang    BIGINT       NOT NULL DEFAULT 0,
    loyalty_points  INT          NOT NULL DEFAULT 0,
    credit_balance  BIGINT       NOT NULL DEFAULT 0,
    tier_override   VARCHAR(32)  NOT NULL DEFAULT '',
    updated_at_ms   BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    KEY idx_customers_phone (store_id, no_telepon),
    KEY idx_customers_updated_id (store_id, updated_at_ms, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS transactions (
    id_transaksi     VARCHAR(64)  NOT NULL,
    store_id         VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    tanggal          VARCHAR(16)  NOT NULL,
    waktu            VARCHAR(16)  NOT NULL,
    kasir            VARCHAR(120) NOT NULL,
    metode_pesanan   VARCHAR(64)  NOT NULL DEFAULT 'Bayar Langsung',
    metode_bayar     VARCHAR(64)  NOT NULL DEFAULT 'Tunai',
    total_harga      BIGINT       NOT NULL DEFAULT 0,
    bayar            BIGINT       NOT NULL DEFAULT 0,
    kembalian        BIGINT       NOT NULL DEFAULT 0,
    status           VARCHAR(32)  NOT NULL DEFAULT 'Selesai',
    detail_item_json LONGTEXT     NOT NULL,
    customer_id      VARCHAR(64)  NULL,
    updated_at_ms    BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id_transaksi),
    KEY idx_trx_tanggal (store_id, tanggal),
    KEY idx_trx_status (store_id, status),
    KEY idx_trx_customer (store_id, customer_id),
    KEY idx_trx_updated_id (store_id, updated_at_ms, id_transaksi)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS cash_flows (
    id_kas           VARCHAR(64)  NOT NULL,
    store_id         VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    tanggal          VARCHAR(16)  NOT NULL,
    waktu            VARCHAR(16)  NOT NULL,
    jenis_transaksi  VARCHAR(32)  NOT NULL,
    metode           VARCHAR(32)  NOT NULL DEFAULT 'Tunai',
    nominal          BIGINT       NOT NULL DEFAULT 0,
    keterangan       TEXT         NOT NULL,
    input_oleh       VARCHAR(120) NOT NULL DEFAULT '',
    updated_at_ms    BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id_kas),
    KEY idx_cash_flows_tanggal (store_id, tanggal),
    KEY idx_cash_flows_updated (store_id, updated_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS suppliers (
    id               VARCHAR(64)  NOT NULL,
    store_id         VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    nama             VARCHAR(150) NOT NULL,
    kontak           VARCHAR(120) NOT NULL DEFAULT '',
    no_telepon       VARCHAR(32)  NOT NULL DEFAULT '',
    alamat           TEXT         NOT NULL,
    kategori_pasokan VARCHAR(100) NOT NULL DEFAULT '',
    catatan          TEXT         NOT NULL,
    updated_at_ms    BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    KEY idx_suppliers_updated (store_id, updated_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS stock_movements (
    id             VARCHAR(64)  NOT NULL,
    store_id       VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    product_id     VARCHAR(64)  NOT NULL,
    nama_produk    VARCHAR(200) NOT NULL,
    jenis          VARCHAR(32)  NOT NULL,
    qty_perubahan  INT          NOT NULL DEFAULT 0,
    stok_sebelum   INT          NOT NULL DEFAULT 0,
    stok_sesudah   INT          NOT NULL DEFAULT 0,
    harga_satuan   BIGINT       NOT NULL DEFAULT 0,
    supplier_id    VARCHAR(64)  NOT NULL DEFAULT '',
    supplier_nama  VARCHAR(150) NOT NULL DEFAULT '',
    no_referensi   VARCHAR(80)  NOT NULL DEFAULT '',
    catatan        TEXT         NOT NULL,
    tanggal        VARCHAR(16)  NOT NULL,
    waktu          VARCHAR(16)  NOT NULL,
    petugas        VARCHAR(120) NOT NULL DEFAULT '',
    updated_at_ms  BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    KEY idx_stock_mov_product (store_id, product_id),
    KEY idx_stock_mov_updated (store_id, updated_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS stock_opname (
    id             VARCHAR(64)  NOT NULL,
    store_id       VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    tanggal        VARCHAR(16)  NOT NULL,
    waktu          VARCHAR(16)  NOT NULL,
    product_id     VARCHAR(64)  NOT NULL,
    nama_produk    VARCHAR(200) NOT NULL,
    stok_sistem    INT          NOT NULL DEFAULT 0,
    stok_fisik     INT          NOT NULL DEFAULT 0,
    selisih        INT          NOT NULL DEFAULT 0,
    nilai_selisih  BIGINT       NOT NULL DEFAULT 0,
    catatan        TEXT         NOT NULL,
    petugas        VARCHAR(120) NOT NULL DEFAULT '',
    updated_at_ms  BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    KEY idx_stock_opname_updated (store_id, updated_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS product_discounts (
    product_id     VARCHAR(64)  NOT NULL,
    store_id       VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    product_name   VARCHAR(200) NOT NULL,
    discount_type  VARCHAR(16)  NOT NULL DEFAULT 'PERCENT',
    discount_value BIGINT       NOT NULL DEFAULT 0,
    active         TINYINT(1)   NOT NULL DEFAULT 1,
    updated_at_ms  BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, product_id),
    KEY idx_discounts_updated (store_id, updated_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS activity_logs (
    id             VARCHAR(64)  NOT NULL,
    store_id       VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    user_id        VARCHAR(64)  NOT NULL DEFAULT '',
    user_name      VARCHAR(150) NOT NULL DEFAULT '',
    user_role      VARCHAR(32)  NOT NULL DEFAULT '',
    category       VARCHAR(64)  NOT NULL DEFAULT '',
    action_title   VARCHAR(200) NOT NULL DEFAULT '',
    description    TEXT         NOT NULL,
    tanggal        VARCHAR(16)  NOT NULL,
    waktu          VARCHAR(16)  NOT NULL,
    created_at_ms  BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    KEY idx_activity_created (store_id, created_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS tutup_kasir (
    id                   VARCHAR(64)  NOT NULL,
    store_id             VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    tanggal              VARCHAR(16)  NOT NULL,
    waktu                VARCHAR(16)  NOT NULL,
    kasir                VARCHAR(120) NOT NULL,
    modal_awal           BIGINT       NOT NULL DEFAULT 0,
    penjualan_tunai      BIGINT       NOT NULL DEFAULT 0,
    penjualan_non_tunai  BIGINT       NOT NULL DEFAULT 0,
    kas_masuk_tunai      BIGINT       NOT NULL DEFAULT 0,
    kas_keluar_tunai     BIGINT       NOT NULL DEFAULT 0,
    kas_seharusnya       BIGINT       NOT NULL DEFAULT 0,
    kas_fisik            BIGINT       NOT NULL DEFAULT 0,
    selisih              BIGINT       NOT NULL DEFAULT 0,
    total_transaksi      INT          NOT NULL DEFAULT 0,
    catatan              TEXT         NOT NULL,
    created_at_ms        BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    KEY idx_tutup_kasir_created (store_id, created_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS promo_vouchers (
    id             VARCHAR(64)  NOT NULL,
    store_id       VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    code           VARCHAR(64)  NOT NULL,
    name           VARCHAR(150) NOT NULL,
    discount_type  VARCHAR(16)  NOT NULL DEFAULT 'PERCENT',
    discount_value BIGINT       NOT NULL DEFAULT 0,
    min_purchase   BIGINT       NOT NULL DEFAULT 0,
    max_discount   BIGINT       NOT NULL DEFAULT 0,
    quota          INT          NOT NULL DEFAULT 0,
    used_count     INT          NOT NULL DEFAULT 0,
    expiry_date    VARCHAR(32)  NOT NULL DEFAULT '',
    min_tier       VARCHAR(32)  NOT NULL DEFAULT 'REGULER',
    active         TINYINT(1)   NOT NULL DEFAULT 1,
    updated_at_ms  BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    UNIQUE KEY uq_promo_store_code (store_id, code),
    KEY idx_vouchers_updated (store_id, updated_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sales_returns (
    id                    VARCHAR(64)  NOT NULL,
    store_id              VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    transaction_id        VARCHAR(64)  NOT NULL,
    customer_id           VARCHAR(64)  NULL,
    customer_name         VARCHAR(150) NOT NULL DEFAULT '',
    customer_phone        VARCHAR(32)  NOT NULL DEFAULT '',
    tanggal               VARCHAR(16)  NOT NULL,
    waktu                 VARCHAR(16)  NOT NULL,
    kasir                 VARCHAR(120) NOT NULL DEFAULT '',
    resolution_mode       VARCHAR(48)  NOT NULL DEFAULT 'REFUND_CASH',
    payment_method        VARCHAR(32)  NOT NULL DEFAULT 'Tunai',
    alasan                VARCHAR(200) NOT NULL DEFAULT '',
    catatan               TEXT         NOT NULL,
    returned_items_json   LONGTEXT     NOT NULL,
    exchange_items_json   LONGTEXT     NOT NULL,
    total_return_value    BIGINT       NOT NULL DEFAULT 0,
    total_exchange_value  BIGINT       NOT NULL DEFAULT 0,
    net_adjustment_amount BIGINT       NOT NULL DEFAULT 0,
    stock_restored_count  INT          NOT NULL DEFAULT 0,
    created_at_ms         BIGINT       NOT NULL DEFAULT 0,
    updated_at_ms         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    KEY idx_returns_trx (store_id, transaction_id),
    KEY idx_returns_updated (store_id, updated_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS custom_items_history (
    id               VARCHAR(64)  NOT NULL,
    store_id         VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    nama_produk      VARCHAR(200) NOT NULL,
    satuan           VARCHAR(32)  NOT NULL DEFAULT 'pcs',
    harga_terakhir   BIGINT       NOT NULL DEFAULT 0,
    usage_count      INT          NOT NULL DEFAULT 1,
    last_used_at_ms  BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    KEY idx_custom_items_used (store_id, last_used_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 2. DEVICE BINDING, TRANSFER REQUESTS & AUDIT LOGS
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS cashier_devices (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    store_id      VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    device_phone  VARCHAR(32)  NOT NULL,
    device_label  VARCHAR(150) NOT NULL DEFAULT '',
    status_device VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',
    bound_email   VARCHAR(190) NOT NULL DEFAULT '',
    bound_at      BIGINT       NOT NULL DEFAULT 0,
    last_seen     BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uq_store_bound_email (store_id, bound_email),
    KEY idx_cashier_devices_phone (store_id, device_phone)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS device_transfer_requests (
    id                     VARCHAR(64)  NOT NULL,
    store_id               VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    cashier_email          VARCHAR(190) NOT NULL,
    old_device_phone       VARCHAR(32)  NOT NULL DEFAULT '',
    requested_device_phone VARCHAR(32)  NOT NULL,
    device_label           VARCHAR(150) NOT NULL DEFAULT '',
    reason                 TEXT         NOT NULL,
    status                 VARCHAR(32)  NOT NULL DEFAULT 'PENDING',
    reviewed_by            VARCHAR(150) NOT NULL DEFAULT '',
    reviewed_at            BIGINT       NOT NULL DEFAULT 0,
    created_at_ms          BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_transfer_store_email (store_id, cashier_email, created_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS device_audit_logs (
    id                    VARCHAR(64)  NOT NULL,
    store_id              VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT_STORE',
    event_type            VARCHAR(64)  NOT NULL,
    cashier_email         VARCHAR(190) NOT NULL DEFAULT '',
    device_phone          VARCHAR(32)  NOT NULL DEFAULT '',
    previous_device_phone VARCHAR(32)  NOT NULL DEFAULT '',
    actor                 VARCHAR(150) NOT NULL DEFAULT '',
    status                VARCHAR(32)  NOT NULL DEFAULT 'INFO',
    detail                TEXT         NOT NULL,
    created_at_ms         BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_audit_store_created (store_id, created_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- 3. API RATE LIMITING
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS api_rate_limits (
    bucket_key        VARCHAR(160) NOT NULL,
    window_start_sec  BIGINT       NOT NULL DEFAULT 0,
    hit_count         INT          NOT NULL DEFAULT 1,
    blocked_until_sec BIGINT       NOT NULL DEFAULT 0,
    updated_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (bucket_key),
    KEY idx_rate_limits_updated (updated_at),
    KEY idx_rate_limits_cleanup (blocked_until_sec, window_start_sec)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
