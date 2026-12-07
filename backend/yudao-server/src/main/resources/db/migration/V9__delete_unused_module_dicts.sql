-- V9（2026-11-18，D-013）：删除未启用模块的字典类型与字典数据
--
-- 背景：官方 PG 种子包含全部模块（MES/OA/HRM/IoT/PMS/FMS/IM/AI/CRM/MALL/BPM/CMS/PAY/WMS/
-- MEMBER/MP 等）的字典；本项目只启用 system/infra/erp，其余模块的菜单在 V2 已停用。
-- 本迁移只保留启用模块与公共字典，其余整批删除。
--
-- 保留白名单（29 个类型名，其中 27 个在 system_dict_type 有类型行、共 127 条数据；
-- system_data_scope / system_menu_type 只有数据行，必须一并保留）：
--   system: system_data_scope, system_menu_type, system_login_result, system_login_type,
--           system_mail_send_status, system_notice_type, system_notify_template_type,
--           system_oauth2_grant_type, system_role_type, system_sms_channel_code,
--           system_sms_receive_status, system_sms_send_status, system_sms_template_type,
--           system_social_type, system_user_sex
--   infra:  infra_api_error_log_process_status, infra_boolean_string, infra_codegen_front_type,
--           infra_codegen_scene, infra_codegen_template_type, infra_config_type,
--           infra_file_storage, infra_job_log_status, infra_job_status, infra_operate_type
--   erp:    erp_audit_status, erp_stock_record_biz_type
--   common: common_status, user_type
--
-- 预检按官方 PG 种子的读数（类型 344 / 数据 1557；保留 27/127；删除 317/1430）断言；
-- 2026-11-19 重建库时发现旧读数 345/1558 多出的是本机 E2E 测试软删字典
-- （e2e_dict_1116，type id=353 / data id=1635），官方种子不含该行。
-- 若库被手工加过字典导致读数漂移，迁移会失败而不是静默扩大删除面。
-- 无外键/触发器依赖；顺序必须先生 data 后删 type。
-- 回滚：使用 .local/module-cleanup-20261118/dict-before.sql（data-only INSERT）。

DO $$
DECLARE
    v_keep text[] := ARRAY[
        'common_status',
        'erp_audit_status',
        'erp_stock_record_biz_type',
        'infra_api_error_log_process_status',
        'infra_boolean_string',
        'infra_codegen_front_type',
        'infra_codegen_scene',
        'infra_codegen_template_type',
        'infra_config_type',
        'infra_file_storage',
        'infra_job_log_status',
        'infra_job_status',
        'infra_operate_type',
        'system_data_scope',
        'system_login_result',
        'system_login_type',
        'system_mail_send_status',
        'system_menu_type',
        'system_notice_type',
        'system_notify_template_type',
        'system_oauth2_grant_type',
        'system_role_type',
        'system_sms_channel_code',
        'system_sms_receive_status',
        'system_sms_send_status',
        'system_sms_template_type',
        'system_social_type',
        'system_user_sex',
        'user_type'
    ];
    v_keep_types integer;
    v_keep_data integer;
    v_deleted_data integer;
    v_deleted_types integer;
BEGIN
    SELECT count(*) INTO v_keep_types FROM system_dict_type WHERE type = ANY (v_keep);
    SELECT count(*) INTO v_keep_data FROM system_dict_data WHERE dict_type = ANY (v_keep);
    IF v_keep_types <> 27 OR v_keep_data <> 127 THEN
        RAISE EXCEPTION 'V9 preflight failed: keep_types=%, keep_data=% (expected 27/127)',
            v_keep_types, v_keep_data;
    END IF;

    DELETE FROM system_dict_data WHERE NOT (dict_type = ANY (v_keep));
    GET DIAGNOSTICS v_deleted_data = ROW_COUNT;
    IF v_deleted_data <> 1430 THEN
        RAISE EXCEPTION 'V9 deleted % dict data rows, expected 1430', v_deleted_data;
    END IF;

    DELETE FROM system_dict_type WHERE NOT (type = ANY (v_keep));
    GET DIAGNOSTICS v_deleted_types = ROW_COUNT;
    IF v_deleted_types <> 317 THEN
        RAISE EXCEPTION 'V9 deleted % dict types, expected 317', v_deleted_types;
    END IF;
END $$;
