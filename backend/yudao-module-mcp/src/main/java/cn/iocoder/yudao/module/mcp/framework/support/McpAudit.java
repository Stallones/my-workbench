package cn.iocoder.yudao.module.mcp.framework.support;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记 MCP 工具方法的审计元数据（与 Spring AI @Tool 配合使用）
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface McpAudit {

    /**
     * 工具名；留空时自动取 @Tool.name() 或方法名
     */
    String toolName() default "";

    /**
     * 所属模块：LABOR / REIMBURSE / PURCHASE / STOCK / MACHINE / ENG / FINANCE_QUERY / MEMORY / MASTER
     */
    String module() default "GENERAL";

    /**
     * 动作类型：READ / WRITE / MEMORY
     */
    String actionType() default "READ";

    /**
     * 默认业务类型：WORK_LOG / REIMBURSE / PURCHASE_IN / PURCHASE_ORDER / MEMORY 等
     */
    String bizType() default "";

}
