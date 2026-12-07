UPDATE system_menu
SET name = '概览',
    update_time = NOW()
WHERE id = 736
  AND deleted = 0;
