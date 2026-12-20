package com.example.ldp.service;

import com.example.ldp.entity.AccountGood;
import com.example.ldp.mapper.AccountGoodMapper;
import com.example.ldp.mapper.AccountBadMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 恢复数据（坑③）与自动过滤演示单测。
 */
class AccountLabServiceTest {

    private AccountGoodMapper goodMapper;
    private AccountBadMapper badMapper;
    private AccountLabService service;

    @BeforeEach
    void setUp() {
        goodMapper = mock(AccountGoodMapper.class);
        badMapper = mock(AccountBadMapper.class);
        service = new AccountLabService(goodMapper, badMapper);
    }

    private AccountGood deletedAccount(Long id, String username) {
        AccountGood a = new AccountGood();
        a.setId(id);
        a.setUsername(username);
        a.setDeleted(1727600000000L); // 已删：时间戳
        return a;
    }

    @Test
    @DisplayName("恢复成功路径：无同名活账号 → restoreById 执行")
    void restoreOk() {
        when(goodMapper.selectDeleted()).thenReturn(
                Collections.singletonList(deletedAccount(9L, "zhangsan")));
        when(goodMapper.selectCount(any())).thenReturn(0L);
        when(goodMapper.restoreById(9L)).thenReturn(1);

        service.restoreGood(9L);

        verify(goodMapper).restoreById(9L);
    }

    @Test
    @DisplayName("坑③：恢复时存在同名活账号 → 明确拒绝，不静默覆盖")
    void restoreConflictRejected() {
        when(goodMapper.selectDeleted()).thenReturn(
                Collections.singletonList(deletedAccount(9L, "zhangsan")));
        when(goodMapper.selectCount(any())).thenReturn(1L);

        assertThrows(com.example.ldp.common.BusinessException.class,
                () -> service.restoreGood(9L));
        verify(goodMapper, never()).restoreById(anyLong());
    }

    @Test
    @DisplayName("坑②演示：MP 方法链 0 条 vs 手写 SQL 1 条（已删数据混入）")
    void autoFilterDemo() {
        when(goodMapper.insert(any(AccountGood.class))).thenAnswer(inv -> {
            ((AccountGood) inv.getArgument(0)).setId(5L);
            return 1;
        });
        // selectCount 两次调用序列：第 1 次 deleteGood 存在校验=1，第 2 次 MP 方法链查已删用户名=0（自动过滤）
        when(goodMapper.selectCount(any(com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper.class)))
                .thenReturn(1L, 0L);
        // 手写 SQL 两次调用：删除前查到 1 条活数据；删除后仍查出 1 条（已删数据混入——坑②）
        AccountGood alive = deletedAccount(5L, "any");
        alive.setDeleted(0L);
        AccountGood deletedRow = deletedAccount(5L, "any");
        when(goodMapper.selectAllByUsernameManual(anyString()))
                .thenReturn(Arrays.asList(alive))
                .thenReturn(Arrays.asList(deletedRow));

        AccountLabService.QueryFilterDemo demo = service.demoAutoFilter();

        assertEquals(1, demo.getBeforeDelete());
        assertEquals(0, demo.getMpMethodChainCount(), "MP 方法链必须自动过滤");
        assertEquals(1, demo.getManualSqlCount(), "手写 SQL 不带条件会查出已删数据");
    }
}
