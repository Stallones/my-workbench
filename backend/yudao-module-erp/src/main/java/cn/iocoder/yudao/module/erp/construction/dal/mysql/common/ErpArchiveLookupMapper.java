package cn.iocoder.yudao.module.erp.construction.dal.mysql.common;

import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * ERP 档案只读解析 Mapper。
 *
 * 本 Mapper 的 IncludingDeleted 查询仅用于历史展示、搜索与读数解析，会穿透逻辑删除；
 * 严禁用于写入、存在性校验或业务办理链路。
 */
@Mapper
public interface ErpArchiveLookupMapper {

    @Select("<script>"
            + "SELECT id, nickname AS name, deleted "
            + "FROM system_users "
            + "<where>"
            + "<choose>"
            + "<when test='ids != null and ids.size() > 0'>"
            + "id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</when>"
            + "<otherwise>1 = 0</otherwise>"
            + "</choose>"
            + "</where>"
            + "</script>")
    List<ArchiveNameRow> selectSystemUsersIncludingDeleted(@Param("ids") Collection<Long> ids);

    @Select("<script>"
            + "SELECT id "
            + "FROM system_users "
            + "<where>"
            + "<choose>"
            + "<when test='keyword != null and keyword.trim() != &quot;&quot;'>"
            + "LOWER(nickname) LIKE CONCAT('%', LOWER(TRIM(#{keyword})), '%')"
            + "</when>"
            + "<otherwise>1 = 0</otherwise>"
            + "</choose>"
            + "</where>"
            + "</script>")
    List<Long> selectSystemUserIdsByNicknameLikeIncludingDeleted(@Param("keyword") String keyword);

    @Select("<script>"
            + "SELECT id, name, no, deleted "
            + "FROM erp_worker "
            + "<where>"
            + "<choose>"
            + "<when test='ids != null and ids.size() > 0'>"
            + "id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</when>"
            + "<otherwise>1 = 0</otherwise>"
            + "</choose>"
            + "</where>"
            + "</script>")
    List<ArchiveNameRow> selectWorkersIncludingDeleted(@Param("ids") Collection<Long> ids);

    @Select("<script>"
            + "SELECT id "
            + "FROM erp_worker "
            + "<where>"
            + "<choose>"
            + "<when test='keyword != null and keyword.trim() != &quot;&quot;'>"
            + "LOWER(name) LIKE CONCAT('%', LOWER(TRIM(#{keyword})), '%')"
            + "</when>"
            + "<otherwise>1 = 0</otherwise>"
            + "</choose>"
            + "</where>"
            + "</script>")
    List<Long> selectWorkerIdsByNameLikeIncludingDeleted(@Param("keyword") String keyword);

    @Select("<script>"
            + "SELECT id, name, deleted "
            + "FROM erp_team "
            + "<where>"
            + "<choose>"
            + "<when test='ids != null and ids.size() > 0'>"
            + "id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</when>"
            + "<otherwise>1 = 0</otherwise>"
            + "</choose>"
            + "</where>"
            + "</script>")
    List<ArchiveNameRow> selectTeamsIncludingDeleted(@Param("ids") Collection<Long> ids);

    @Select("<script>"
            + "SELECT id "
            + "FROM erp_team "
            + "<where>"
            + "<choose>"
            + "<when test='keyword != null and keyword.trim() != &quot;&quot;'>"
            + "LOWER(name) LIKE CONCAT('%', LOWER(TRIM(#{keyword})), '%')"
            + "</when>"
            + "<otherwise>1 = 0</otherwise>"
            + "</choose>"
            + "</where>"
            + "</script>")
    List<Long> selectTeamIdsByNameLikeIncludingDeleted(@Param("keyword") String keyword);

    @Select("<script>"
            + "SELECT id, name, deleted "
            + "FROM erp_work_type "
            + "<where>"
            + "<choose>"
            + "<when test='ids != null and ids.size() > 0'>"
            + "id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</when>"
            + "<otherwise>1 = 0</otherwise>"
            + "</choose>"
            + "</where>"
            + "</script>")
    List<ArchiveNameRow> selectWorkTypesIncludingDeleted(@Param("ids") Collection<Long> ids);

    @Select("<script>"
            + "SELECT id, name, deleted "
            + "FROM erp_supplier "
            + "<where>"
            + "<choose>"
            + "<when test='ids != null and ids.size() > 0'>"
            + "id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</when>"
            + "<otherwise>1 = 0</otherwise>"
            + "</choose>"
            + "</where>"
            + "</script>")
    List<ArchiveNameRow> selectSuppliersIncludingDeleted(@Param("ids") Collection<Long> ids);

    @Select("<script>"
            + "SELECT id, code, name, deleted "
            + "FROM erp_pricing_item "
            + "<where>"
            + "<choose>"
            + "<when test='ids != null and ids.size() > 0'>"
            + "id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</when>"
            + "<otherwise>1 = 0</otherwise>"
            + "</choose>"
            + "</where>"
            + "</script>")
    List<ArchiveItemRow> selectPricingItemsIncludingDeleted(@Param("ids") Collection<Long> ids);

    @Select("<script>"
            + "SELECT id, code, name, deleted "
            + "FROM erp_purchase_catalog "
            + "<where>"
            + "<choose>"
            + "<when test='ids != null and ids.size() > 0'>"
            + "id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</when>"
            + "<otherwise>1 = 0</otherwise>"
            + "</choose>"
            + "</where>"
            + "</script>")
    List<ArchiveItemRow> selectPurchaseCatalogsIncludingDeleted(@Param("ids") Collection<Long> ids);

    @Select("<script>"
            + "SELECT id, item_code AS code, item_name AS name, "
            + "       COALESCE(NULLIF(stock_unit, ''), unit) AS unit, "
            + "       spec, material_source AS materialSource, quantity, deleted "
            + "FROM erp_boq_item "
            + "<where>"
            + "<choose>"
            + "<when test='ids != null and ids.size() > 0'>"
            + "id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</when>"
            + "<otherwise>1 = 0</otherwise>"
            + "</choose>"
            + "</where>"
            + "</script>")
    List<ArchiveItemRow> selectBoqItemsIncludingDeleted(@Param("ids") Collection<Long> ids);

    @Data
    class ArchiveNameRow {

        private Long id;
        private String name;
        private String no;
        private Integer deleted;

    }

    @Data
    class ArchiveItemRow {

        private Long id;
        private String code;
        private String name;
        private String unit;
        private String spec;
        private String materialSource;
        private java.math.BigDecimal quantity;
        private Integer deleted;

    }

}
