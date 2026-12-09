package com.example.dst.lock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 释放锁 Lua 脚本单测：脚本结构就是安全语义，改动必须同步本测试。
 */
class UnlockScriptTest {

    @Test
    @DisplayName("脚本必须「先校验持有者再删除」，且原子执行")
    void scriptSemantics() {
        String lua = RedisDistributedLock.UNLOCK_LUA;
        assertTrue(lua.contains("GET"), "第一步：读出当前持有者");
        assertTrue(lua.contains("ARGV[1]"), "与自己的 value 比较");
        assertTrue(lua.contains("DEL"), "匹配才删除");
        assertTrue(lua.indexOf("GET") < lua.indexOf("DEL"), "校验必须发生在删除之前");
    }
}
