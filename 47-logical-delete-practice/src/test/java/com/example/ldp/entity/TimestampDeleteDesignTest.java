package com.example.ldp.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 时间戳删除法的设计锁定测试：注解值与 schema 唯一索引结构——
 * 这两处是坑①解法的全部载体，改动它们必须改测试（防回归）。
 */
class TimestampDeleteDesignTest {

    @Test
    @DisplayName("@TableLogic：value=0、delval=毫秒时间戳表达式")
    void tableLogicAnnotation() throws Exception {
        Field deleted = AccountGood.class.getDeclaredField("deleted");
        TableLogic logic = deleted.getAnnotation(TableLogic.class);
        assertNotNull(logic, "deleted 必须标注 @TableLogic");
        assertEquals("0", logic.value(), "未删除值必须是 0");
        assertTrue(logic.delval().contains("UNIX_TIMESTAMP"),
                "delval 必须是毫秒时间戳表达式（不是常量 1），否则唯一索引冲突");
    }

    @Test
    @DisplayName("schema：account_good 唯一索引必须带 deleted 字段")
    void schemaUniqueIndex() throws Exception {
        String sql = new String(Files.readAllBytes(
                Paths.get("docs/sql/schema.sql")), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(sql.contains("uk_username_deleted (username, deleted)"),
                "唯一索引必须是 uk(username, deleted)");
        assertTrue(sql.contains("account_bad"), "反面教材表必须保留用于演示");
    }

    @Test
    @DisplayName("deleted 字段类型为 Long（容纳毫秒时间戳）")
    void deletedFieldType() throws Exception {
        Field deleted = AccountGood.class.getDeclaredField("deleted");
        assertEquals(Long.class, deleted.getType(), "deleted 必须是 Long——Integer 存不下时间戳");
    }
}
