-- =============================================================================
-- V73: 报销单与附件单一事实来源收敛
--   1. erp_fin_reimburse: 回填后移除重复列 amount / expense_date（统一为 total_amount / reimburse_date）
--   2. erp_fin_attachment: 去重历史重复 URL，迁移 proof_images / image_urls，建立部分唯一索引
--   3. 删除双重存储列 erp_fin_reimburse.proof_images 与 erp_eng_change_order.image_urls
-- =============================================================================

SET lock_timeout = '5s';

-- -----------------------------------------------------------------------------
-- 1. erp_fin_reimburse: 合并重复金额/日期列并删除快捷别名列
-- -----------------------------------------------------------------------------
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'erp_fin_reimburse'
          AND column_name = 'amount'
    ) THEN
        EXECUTE '
            UPDATE erp_fin_reimburse
            SET total_amount = COALESCE(NULLIF(total_amount, 0), amount, 0)
            WHERE total_amount = 0
              AND amount IS NOT NULL
              AND amount <> 0
        ';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'erp_fin_reimburse'
          AND column_name = 'expense_date'
    ) THEN
        EXECUTE '
            UPDATE erp_fin_reimburse
            SET reimburse_date = COALESCE(reimburse_date, expense_date)
            WHERE reimburse_date IS NULL
              AND expense_date IS NOT NULL
        ';
    END IF;
END $$;

DROP INDEX IF EXISTS idx_erp_fin_reimburse_05;
DROP INDEX IF EXISTS idx_erp_fin_reimburse_expense_date;

ALTER TABLE erp_fin_reimburse
    DROP COLUMN IF EXISTS amount,
    DROP COLUMN IF EXISTS expense_date;

-- -----------------------------------------------------------------------------
-- 2. erp_fin_attachment: 归一化 URL 并软删除历史重复行（保留最小 id）
-- -----------------------------------------------------------------------------
UPDATE erp_fin_attachment
SET file_url = btrim(file_url)
WHERE deleted = 0
  AND file_url IS NOT NULL
  AND file_url <> btrim(file_url);

UPDATE erp_fin_attachment a
SET deleted = 1
FROM (
    SELECT id,
           ROW_NUMBER() OVER (
               PARTITION BY biz_type, biz_id, btrim(file_url)
               ORDER BY id ASC
           ) AS rn
    FROM erp_fin_attachment
    WHERE deleted = 0
) dup
WHERE a.id = dup.id
  AND dup.rn > 1;

-- -----------------------------------------------------------------------------
-- 3. 迁移 erp_fin_reimburse.proof_images 与 erp_eng_change_order.image_urls 到 erp_fin_attachment
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION pg_temp.extract_attachment_file_name(raw_url text)
RETURNS varchar(255)
LANGUAGE plpgsql
AS $$
DECLARE
    path_part text;
    segment text;
    dot_pos integer;
    ext text;
BEGIN
    IF raw_url IS NULL OR btrim(raw_url) = '' THEN
        RETURN '';
    END IF;
    path_part := split_part(split_part(btrim(raw_url), '?', 1), '#', 1);
    WHILE length(path_part) > 1 AND right(path_part, 1) = '/' LOOP
        path_part := left(path_part, length(path_part) - 1);
    END LOOP;
    segment := regexp_replace(path_part, '^.*/', '');
    IF length(segment) <= 255 THEN
        RETURN segment;
    END IF;
    dot_pos := length(segment) - strpos(reverse(segment), '.') + 1;
    IF strpos(reverse(segment), '.') > 0 AND dot_pos > 1 THEN
        ext := substring(segment FROM dot_pos);
        IF length(ext) <= 32 AND 255 > length(ext) THEN
            RETURN left(segment, 255 - length(ext)) || ext;
        END IF;
    END IF;
    RETURN left(segment, 255);
END;
$$;

DO $$
DECLARE
    rec record;
    raw_val text;
    url_item text;
    url_list text[];
    parsed_json jsonb;
BEGIN
    -- 3a. erp_fin_reimburse.proof_images -> biz_type = 'REIMBURSE'
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'erp_fin_reimburse'
          AND column_name = 'proof_images'
    ) THEN
        FOR rec IN
            EXECUTE 'SELECT id, proof_images, creator, create_time FROM erp_fin_reimburse
                     WHERE deleted = 0
                       AND proof_images IS NOT NULL
                       AND btrim(proof_images) NOT IN ('''', ''[]'')
                     ORDER BY id ASC'
        LOOP
            raw_val := btrim(rec.proof_images);
            url_list := ARRAY[]::text[];
            IF left(raw_val, 1) = '[' THEN
                BEGIN
                    parsed_json := raw_val::jsonb;
                    IF jsonb_typeof(parsed_json) = 'array' THEN
                        SELECT COALESCE(array_agg(btrim(elem)), ARRAY[]::text[])
                        INTO url_list
                        FROM jsonb_array_elements_text(parsed_json) AS elem
                        WHERE btrim(elem) <> '';
                    END IF;
                EXCEPTION WHEN invalid_text_representation THEN
                    url_list := ARRAY[raw_val];
                END;
            ELSE
                url_list := ARRAY[raw_val];
            END IF;

            FOREACH url_item IN ARRAY url_list LOOP
                IF url_item IS NOT NULL AND btrim(url_item) <> '' THEN
                    INSERT INTO erp_fin_attachment (
                        id, biz_type, biz_id, file_id, file_url, file_name,
                        file_size, remark, creator, create_time, updater, update_time, deleted
                    )
                    SELECT nextval('erp_fin_attachment_seq'),
                           'REIMBURSE',
                           rec.id,
                           NULL,
                           btrim(url_item),
                           pg_temp.extract_attachment_file_name(url_item),
                           NULL,
                           NULL,
                           COALESCE(rec.creator, ''),
                           COALESCE(rec.create_time, CURRENT_TIMESTAMP),
                           COALESCE(rec.creator, ''),
                           COALESCE(rec.create_time, CURRENT_TIMESTAMP),
                           0
                    WHERE NOT EXISTS (
                        SELECT 1
                        FROM erp_fin_attachment existing
                        WHERE existing.deleted = 0
                          AND existing.biz_type = 'REIMBURSE'
                          AND existing.biz_id = rec.id
                          AND btrim(existing.file_url) = btrim(url_item)
                    );
                END IF;
            END LOOP;
        END LOOP;
    END IF;

    -- 3b. erp_eng_change_order.image_urls -> biz_type = 'CHANGE_ORDER'
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'erp_eng_change_order'
          AND column_name = 'image_urls'
    ) THEN
        FOR rec IN
            EXECUTE 'SELECT id, image_urls, creator, create_time FROM erp_eng_change_order
                     WHERE deleted = 0
                       AND image_urls IS NOT NULL
                       AND btrim(image_urls) NOT IN ('''', ''[]'')
                     ORDER BY id ASC'
        LOOP
            raw_val := btrim(rec.image_urls);
            url_list := ARRAY[]::text[];
            IF left(raw_val, 1) = '[' THEN
                BEGIN
                    parsed_json := raw_val::jsonb;
                    IF jsonb_typeof(parsed_json) = 'array' THEN
                        SELECT COALESCE(array_agg(btrim(elem)), ARRAY[]::text[])
                        INTO url_list
                        FROM jsonb_array_elements_text(parsed_json) AS elem
                        WHERE btrim(elem) <> '';
                    END IF;
                EXCEPTION WHEN invalid_text_representation THEN
                    url_list := ARRAY[raw_val];
                END;
            ELSE
                url_list := ARRAY[raw_val];
            END IF;

            FOREACH url_item IN ARRAY url_list LOOP
                IF url_item IS NOT NULL AND btrim(url_item) <> '' THEN
                    INSERT INTO erp_fin_attachment (
                        id, biz_type, biz_id, file_id, file_url, file_name,
                        file_size, remark, creator, create_time, updater, update_time, deleted
                    )
                    SELECT nextval('erp_fin_attachment_seq'),
                           'CHANGE_ORDER',
                           rec.id,
                           NULL,
                           btrim(url_item),
                           pg_temp.extract_attachment_file_name(url_item),
                           NULL,
                           NULL,
                           COALESCE(rec.creator, ''),
                           COALESCE(rec.create_time, CURRENT_TIMESTAMP),
                           COALESCE(rec.creator, ''),
                           COALESCE(rec.create_time, CURRENT_TIMESTAMP),
                           0
                    WHERE NOT EXISTS (
                        SELECT 1
                        FROM erp_fin_attachment existing
                        WHERE existing.deleted = 0
                          AND existing.biz_type = 'CHANGE_ORDER'
                          AND existing.biz_id = rec.id
                          AND btrim(existing.file_url) = btrim(url_item)
                    );
                END IF;
            END LOOP;
        END LOOP;
    END IF;
END $$;

-- 再次去重兜底并建立唯一索引（确保 STO-2 单写者库表级幂等）
UPDATE erp_fin_attachment a
SET deleted = 1
FROM (
    SELECT id,
           ROW_NUMBER() OVER (
               PARTITION BY biz_type, biz_id, btrim(file_url)
               ORDER BY id ASC
           ) AS rn
    FROM erp_fin_attachment
    WHERE deleted = 0
) dup
WHERE a.id = dup.id
  AND dup.rn > 1;

CREATE UNIQUE INDEX IF NOT EXISTS uk_erp_fin_attachment_biz_url
    ON erp_fin_attachment (biz_type, biz_id, file_url)
    WHERE deleted = 0;

-- -----------------------------------------------------------------------------
-- 4. 删除双重存储 JSON 列
-- -----------------------------------------------------------------------------
ALTER TABLE erp_fin_reimburse
    DROP COLUMN IF EXISTS proof_images;

ALTER TABLE erp_eng_change_order
    DROP COLUMN IF EXISTS image_urls;
