-- ============================================================================
-- KASIR KU — MIGRASI DATABASE V2 (EXPAND-ONLY, ZERO-DOWNTIME)
-- Kompatibel dengan MySQL 8.0+ / MariaDB 10.6+
--
-- AMAN UNTUK V1:
-- - Tidak mengubah atau mengunci tabel v1 mana pun.
-- - Tidak menggunakan DROP TABLE / ALTER TABLE pada tabel lama.
-- - Import file ini di phpMyAdmin SEBELUM mengaktifkan slot v2.
-- ============================================================================

SET NAMES utf8mb4;
SET time_zone = '+07:00';

-- 1. Feature flags (untuk menyalakan/mematikan fitur baru secara aman tanpa rilis ulang)
CREATE TABLE IF NOT EXISTS feature_flags (
    store_id       VARCHAR(64)  NOT NULL,
    flag_key       VARCHAR(80)  NOT NULL,
    is_enabled     TINYINT(1)   NOT NULL DEFAULT 1,
    note           VARCHAR(255) NOT NULL DEFAULT '',
    updated_by     VARCHAR(64)  NOT NULL DEFAULT '',
    updated_at_ms  BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, flag_key),
    KEY idx_feature_flags_enabled (store_id, is_enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Varian produk opsional (SKU, harga, stok, atribut JSON)
CREATE TABLE IF NOT EXISTS product_variants (
    id              VARCHAR(64)  NOT NULL,
    store_id        VARCHAR(64)  NOT NULL,
    product_id      VARCHAR(64)  NOT NULL,
    sku             VARCHAR(80)  NOT NULL DEFAULT '',
    variant_name    VARCHAR(150) NOT NULL,
    attributes_json TEXT         NOT NULL,
    harga_beli      BIGINT       NOT NULL DEFAULT 0,
    harga_jual      BIGINT       NOT NULL DEFAULT 0,
    stok            INT          NOT NULL DEFAULT 0,
    is_unlimited    TINYINT(1)   NOT NULL DEFAULT 0,
    is_active       TINYINT(1)   NOT NULL DEFAULT 1,
    updated_at_ms   BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    KEY idx_variants_product (store_id, product_id, is_active),
    KEY idx_variants_sku (store_id, sku)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Meja Dine-In & QR Code Meja (Signed URL HMAC + rotasi token instan)
CREATE TABLE IF NOT EXISTS outlet_tables (
    store_id       VARCHAR(64)  NOT NULL,
    table_code     VARCHAR(40)  NOT NULL,
    table_name     VARCHAR(100) NOT NULL,
    capacity       INT          NOT NULL DEFAULT 4,
    token_version  INT          NOT NULL DEFAULT 1,
    is_active      TINYINT(1)   NOT NULL DEFAULT 1,
    updated_at_ms  BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, table_code),
    KEY idx_outlet_tables_active (store_id, is_active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. Pengaturan Pembayaran Non-Tunai Toko (QRIS & Multi-Rekening Transfer Bank)
-- CATATAN KEBIJAKAN: Khusus transaksi barang/jasa/reservasi FISIK toko (bukan fitur digital aplikasi).
CREATE TABLE IF NOT EXISTS payment_methods_config (
    id              VARCHAR(64)  NOT NULL,
    store_id        VARCHAR(64)  NOT NULL,
    method_type     VARCHAR(24)  NOT NULL, -- 'QRIS' | 'BANK_TRANSFER'
    label           VARCHAR(120) NOT NULL,
    bank_name       VARCHAR(80)  NOT NULL DEFAULT '',
    account_number  VARCHAR(64)  NOT NULL DEFAULT '',
    account_holder  VARCHAR(120) NOT NULL DEFAULT '',
    qris_image_url  TEXT         NOT NULL,
    fee_type        VARCHAR(16)  NOT NULL DEFAULT 'NOMINAL', -- 'NOMINAL' | 'PERCENT'
    fee_value       BIGINT       NOT NULL DEFAULT 0,
    instructions    TEXT         NOT NULL,
    is_active       TINYINT(1)   NOT NULL DEFAULT 1,
    sort_order      INT          NOT NULL DEFAULT 0,
    updated_at_ms   BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    KEY idx_pay_cfg_active (store_id, method_type, is_active, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. Counter nomor antrean atomik per outlet & hari (FIFO)
CREATE TABLE IF NOT EXISTS queue_counters (
    store_id       VARCHAR(64) NOT NULL,
    queue_date     CHAR(10)    NOT NULL, -- YYYY-MM-DD
    last_seq       INT         NOT NULL DEFAULT 0,
    updated_at_ms  BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, queue_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 6. Muara Tunggal Menu Pesanan (QR Meja, Web Self-Order, Reservasi, POS Kasir)
CREATE TABLE IF NOT EXISTS orders (
    id                  VARCHAR(64)  NOT NULL,
    store_id            VARCHAR(64)  NOT NULL,
    source              VARCHAR(32)  NOT NULL DEFAULT 'POS_CASHIER', -- QR_MEJA | WEB_SELF_ORDER | RESERVATION | POS_CASHIER
    queue_date          CHAR(10)     NOT NULL, -- YYYY-MM-DD
    queue_seq           INT          NOT NULL,
    queue_code          VARCHAR(16)  NOT NULL, -- mis. A-001
    service_mode        VARCHAR(24)  NOT NULL DEFAULT 'TAKE_AWAY',   -- DINE_IN | TAKE_AWAY
    table_code          VARCHAR(40)  NOT NULL DEFAULT '',
    customer_name       VARCHAR(150) NOT NULL DEFAULT '',
    customer_whatsapp   VARCHAR(32)  NOT NULL DEFAULT '', -- normalisasi 628...
    customer_note       TEXT         NOT NULL,
    payment_method      VARCHAR(24)  NOT NULL DEFAULT 'TUNAI',       -- TUNAI | QRIS | BANK_TRANSFER
    payment_method_id   VARCHAR(64)  NOT NULL DEFAULT '',
    payment_status      VARCHAR(32)  NOT NULL DEFAULT 'UNPAID',      -- UNPAID | WAITING_PROOF | WAITING_VALIDATION | PAID | REJECTED
    order_status        VARCHAR(32)  NOT NULL DEFAULT 'MENUNGGU_VALIDASI',
    subtotal            BIGINT       NOT NULL DEFAULT 0,
    discount_total      BIGINT       NOT NULL DEFAULT 0,
    service_fee         BIGINT       NOT NULL DEFAULT 0,
    tax_amount          BIGINT       NOT NULL DEFAULT 0,
    payment_fee         BIGINT       NOT NULL DEFAULT 0,
    grand_total         BIGINT       NOT NULL DEFAULT 0,
    rejection_reason    VARCHAR(255) NOT NULL DEFAULT '',
    tracking_token_hash CHAR(64)     NOT NULL DEFAULT '', -- SHA-256 token pelacakan publik
    is_edited           TINYINT(1)   NOT NULL DEFAULT 0,
    is_deleted          TINYINT(1)   NOT NULL DEFAULT 0,
    deleted_reason      VARCHAR(255) NOT NULL DEFAULT '',
    version             INT          NOT NULL DEFAULT 1,
    created_by          VARCHAR(64)  NOT NULL DEFAULT '',
    created_at_ms       BIGINT       NOT NULL DEFAULT 0,
    updated_at_ms       BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    UNIQUE KEY uq_orders_store_queue (store_id, queue_date, queue_seq),
    KEY idx_orders_board (store_id, queue_date, is_deleted, order_status, queue_seq),
    KEY idx_orders_updated (store_id, updated_at_ms),
    KEY idx_orders_wa (store_id, customer_whatsapp)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 7. Detail item pesanan (harga dihitung ulang di server)
CREATE TABLE IF NOT EXISTS order_items (
    id              VARCHAR(64)  NOT NULL,
    store_id        VARCHAR(64)  NOT NULL,
    order_id        VARCHAR(64)  NOT NULL,
    product_id      VARCHAR(64)  NOT NULL DEFAULT '',
    variant_id      VARCHAR(64)  NOT NULL DEFAULT '',
    item_name       VARCHAR(200) NOT NULL,
    variant_label   VARCHAR(120) NOT NULL DEFAULT '',
    unit_price      BIGINT       NOT NULL DEFAULT 0,
    qty             INT          NOT NULL DEFAULT 1,
    item_note       VARCHAR(255) NOT NULL DEFAULT '',
    line_total      BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    KEY idx_order_items_order (store_id, order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 8. Bukti bayar Non-Tunai (disimpan di folder privat, bukan URL publik terbuka)
CREATE TABLE IF NOT EXISTS order_payments (
    id                VARCHAR(64)  NOT NULL,
    store_id          VARCHAR(64)  NOT NULL,
    order_id          VARCHAR(64)  NOT NULL,
    payment_method    VARCHAR(24)  NOT NULL, -- QRIS | BANK_TRANSFER
    amount            BIGINT       NOT NULL DEFAULT 0,
    proof_storage_key VARCHAR(255) NOT NULL DEFAULT '',
    proof_mime        VARCHAR(64)  NOT NULL DEFAULT '',
    proof_size        INT          NOT NULL DEFAULT 0,
    review_status     VARCHAR(24)  NOT NULL DEFAULT 'PENDING', -- PENDING | APPROVED | REJECTED
    reviewed_by       VARCHAR(64)  NOT NULL DEFAULT '',
    reviewed_at_ms    BIGINT       NOT NULL DEFAULT 0,
    reject_reason     VARCHAR(255) NOT NULL DEFAULT '',
    created_at_ms     BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    KEY idx_order_payments_order (store_id, order_id, created_at_ms),
    KEY idx_order_payments_status (store_id, review_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 9. Reservasi Meja & Jadwal (konversi ke tiket Menu Pesanan aktif)
CREATE TABLE IF NOT EXISTS reservations (
    id                  VARCHAR(64)  NOT NULL,
    store_id            VARCHAR(64)  NOT NULL,
    table_code          VARCHAR(40)  NOT NULL DEFAULT '',
    reserved_for_ms     BIGINT       NOT NULL,
    guest_count         INT          NOT NULL DEFAULT 2,
    customer_name       VARCHAR(150) NOT NULL,
    customer_whatsapp   VARCHAR(32)  NOT NULL DEFAULT '',
    dp_amount           BIGINT       NOT NULL DEFAULT 0,
    dp_method           VARCHAR(24)  NOT NULL DEFAULT 'TUNAI',
    status              VARCHAR(24)  NOT NULL DEFAULT 'PENDING', -- PENDING | CONFIRMED | CHECKED_IN | NO_SHOW | CANCELLED
    notes               TEXT         NOT NULL,
    converted_order_id  VARCHAR(64)  NOT NULL DEFAULT '',
    created_at_ms       BIGINT       NOT NULL DEFAULT 0,
    updated_at_ms       BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    KEY idx_reservations_schedule (store_id, status, reserved_for_ms),
    KEY idx_reservations_table (store_id, table_code, reserved_for_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 10. Registrasi token FCM perangkat kasir/admin untuk pop-up HP real-time
CREATE TABLE IF NOT EXISTS fcm_tokens (
    id             VARCHAR(64)  NOT NULL,
    store_id       VARCHAR(64)  NOT NULL,
    user_id        VARCHAR(64)  NOT NULL,
    device_id      VARCHAR(128) NOT NULL,
    fcm_token      VARCHAR(512) NOT NULL,
    platform       VARCHAR(24)  NOT NULL DEFAULT 'android',
    is_active      TINYINT(1)   NOT NULL DEFAULT 1,
    last_seen_ms   BIGINT       NOT NULL DEFAULT 0,
    updated_at_ms  BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    UNIQUE KEY uq_fcm_store_device (store_id, user_id, device_id),
    KEY idx_fcm_active (store_id, is_active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 11. Log event notifikasi untuk deduplikasi (FCM + polling fallback)
CREATE TABLE IF NOT EXISTS notification_events (
    event_id       VARCHAR(64)  NOT NULL,
    store_id       VARCHAR(64)  NOT NULL,
    order_id       VARCHAR(64)  NOT NULL DEFAULT '',
    event_type     VARCHAR(40)  NOT NULL, -- NEW_ORDER | PAYMENT_PROOF_UPLOADED | ORDER_STATUS_CHANGED | ORDER_EDITED | ORDER_DELETED
    payload_json   TEXT         NOT NULL,
    created_at_ms  BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, event_id),
    KEY idx_notif_events_since (store_id, created_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 12. Kunci idempotensi agar request ganda tidak membuat pesanan dobel
CREATE TABLE IF NOT EXISTS idempotency_keys (
    store_id       VARCHAR(64)  NOT NULL,
    idem_key       VARCHAR(128) NOT NULL,
    endpoint       VARCHAR(120) NOT NULL,
    request_hash   CHAR(64)     NOT NULL,
    response_code  INT          NOT NULL DEFAULT 200,
    response_json  MEDIUMTEXT   NOT NULL,
    expires_at_ms  BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, idem_key, endpoint),
    KEY idx_idem_expires (expires_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 13. Audit trail lengkap v2 (stok kritis, edit/hapus transaksi, validasi bayar, rotasi QR meja)
CREATE TABLE IF NOT EXISTS audit_logs_v2 (
    id             VARCHAR(64)  NOT NULL,
    store_id       VARCHAR(64)  NOT NULL,
    actor_user_id  VARCHAR(64)  NOT NULL DEFAULT '',
    actor_role     VARCHAR(32)  NOT NULL DEFAULT '',
    entity_type    VARCHAR(48)  NOT NULL,
    entity_id      VARCHAR(64)  NOT NULL DEFAULT '',
    action         VARCHAR(64)  NOT NULL,
    reason         VARCHAR(255) NOT NULL DEFAULT '',
    before_json    MEDIUMTEXT   NOT NULL,
    after_json     MEDIUMTEXT   NOT NULL,
    ip_addr        VARCHAR(64)  NOT NULL DEFAULT '',
    created_at_ms  BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (store_id, id),
    KEY idx_audit_v2_entity (store_id, entity_type, entity_id, created_at_ms),
    KEY idx_audit_v2_created (store_id, created_at_ms)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 14. Info rilis aman Google Play In-App Update (tanpa sideloading APK)
CREATE TABLE IF NOT EXISTS app_releases (
    id                         VARCHAR(64)  NOT NULL,
    platform                   VARCHAR(24)  NOT NULL DEFAULT 'android',
    latest_version_code        INT          NOT NULL DEFAULT 1,
    min_supported_version_code INT          NOT NULL DEFAULT 1,
    latest_version_name        VARCHAR(32)  NOT NULL DEFAULT '1.0',
    update_priority            INT          NOT NULL DEFAULT 0, -- 0..5 Play In-App Update
    changelog_md               TEXT         NOT NULL,
    play_store_url             VARCHAR(255) NOT NULL DEFAULT 'https://play.google.com/store/apps/details?id=com.aistudio.kasirku.mreugj',
    is_active                  TINYINT(1)   NOT NULL DEFAULT 1,
    updated_at_ms              BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_app_releases_platform (platform, is_active, latest_version_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
