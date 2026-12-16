package com.example.bps.push;

import com.example.bps.entity.PushUser;
import com.example.bps.mapper.PushRecordMapper;
import com.example.bps.mapper.PushUserMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 推送进度与 naive 保护上限单测。
 */
class PushServiceTest {

    @Test
    @DisplayName("进度计数：pushed/failed 累加，percent 正确，finish 停 running")
    void progressLifecycle() {
        PushProgress progress = new PushProgress();
        progress.begin("t1", 200);
        progress.markPushed(50);
        progress.markFailed(50);
        progress.markPushed(100);

        PushProgress.Snapshot snap = progress.snapshot();
        assertEquals(150, snap.getPushed());
        assertEquals(50, snap.getFailed());
        assertEquals(100, snap.getPercent());
        assertTrue(snap.isRunning());

        progress.finish();
        assertFalse(progress.snapshot().isRunning());
    }

    @Test
    @DisplayName("naive 保护：用户数超过上限时不推送并说明内存爆炸")
    void naiveCap() {
        PushUserMapper userMapper = mock(PushUserMapper.class);
        PushRecordMapper recordMapper = mock(PushRecordMapper.class);
        PushService service = new PushService(userMapper, recordMapper, new PushProgress());

        List<PushUser> all = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            PushUser u = new PushUser();
            u.setId((long) i);
            u.setUsername("u" + i);
            all.add(u);
        }
        when(userMapper.selectList(null)).thenReturn(all);

        PushService.NaiveResult result = service.pushNaive("公告", 50);

        assertEquals(100, result.getLoadedUsers());
        assertEquals(0, result.getPushed(), "超过上限绝不能继续推送");
        assertTrue(result.getMessage().contains("内存爆炸"));
    }
}
