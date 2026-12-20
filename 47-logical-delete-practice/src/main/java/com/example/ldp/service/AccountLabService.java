package com.example.ldp.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.ldp.common.BusinessException;
import com.example.ldp.entity.AccountBad;
import com.example.ldp.entity.AccountGood;
import com.example.ldp.mapper.AccountBadMapper;
import com.example.ldp.mapper.AccountGoodMapper;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 逻辑删除三大坑的实验服务。
 *
 * <p>坑①（唯一索引）：删除时把 deleted 写成当前毫秒时间戳（而非 1），
 * uk(username, deleted) 永不冲突——这个时间戳删除法就是生产标准答案；
 * 对照 account_bad（uk 只有 username，deleted 存 0/1）演示冲突异常。</p>
 *
 * <p>坑②（查询自动过滤）：MP 方法链自动追加 deleted 过滤；手写
 * @Select/@Update 不追加——恢复与回收站必须手写 SQL，同时这也意味着
 * 手写查询想查活数据必须自己带条件，否则已删数据混入结果。</p>
 *
 * <p>坑③（恢复）：restore 前检查同名活账号，冲突明确拒绝（而不是
 * 静默覆盖）；恢复动作留审计日志。</p>
 */
@Slf4j
@Service
public class AccountLabService {

    /** MP 全局逻辑删除字段值：未删除 */
    public static final long NOT_DELETED = 0L;

    private final AccountGoodMapper goodMapper;
    private final AccountBadMapper badMapper;

    public AccountLabService(AccountGoodMapper goodMapper, AccountBadMapper badMapper) {
        this.goodMapper = goodMapper;
        this.badMapper = badMapper;
    }

    // ==================== 正确设计：时间戳删除法 ====================

    /** 创建：deleted 显式置 0（未删除值） */
    @Transactional(rollbackFor = Exception.class)
    public AccountGood createGood(String username, String nickname) {
        AccountGood account = new AccountGood();
        account.setUsername(username);
        account.setNickname(nickname);
        account.setDeleted(NOT_DELETED);
        account.setCreateTime(LocalDateTime.now());
        goodMapper.insert(account);
        return account;
    }

    /**
     * 删除：deleteById 走 @TableLogic 的 delval 表达式——MP 自动把
     * deleted 写成当前毫秒时间戳（不是 1！）。时间戳保证同一用户名
     * 删 N 次也有 N 个不同的 deleted 值，唯一索引 uk(username, deleted)
     * 永不冲突——坑①的解法（对比 account_bad 演示冲突）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteGood(Long id) {
        Long alive = goodMapper.selectCount(new LambdaQueryWrapper<AccountGood>()
                .eq(AccountGood::getId, id)
                .eq(AccountGood::getDeleted, NOT_DELETED));
        if (alive == null || alive == 0) {
            throw new BusinessException("账号不存在或已删除");
        }
        goodMapper.deleteById(id);
        log.info("账号 [{}] 已逻辑删除，deleted=UNIX_TIMESTAMP()*1000", id);
    }

    /** 回收站：已删账号（MP 方法链查不到，必须手写 SQL） */
    public List<AccountGood> recycleBin() {
        return goodMapper.selectDeleted();
    }

    /**
     * 恢复（坑③）：deleted 改回 0。
     * 恢复前校验同名活账号——冲突明确拒绝，不静默覆盖。
     */
    @Transactional(rollbackFor = Exception.class)
    public void restoreGood(Long id) {
        AccountGood deleted = goodMapper.selectDeleted().stream()
                .filter(a -> a.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new BusinessException("回收站中不存在该账号"));
        Long sameNameAlive = goodMapper.selectCount(new LambdaQueryWrapper<AccountGood>()
                .eq(AccountGood::getUsername, deleted.getUsername())
                .eq(AccountGood::getDeleted, NOT_DELETED));
        if (sameNameAlive != null && sameNameAlive > 0) {
            throw new BusinessException("恢复失败：已存在同名活账号 [" + deleted.getUsername()
                    + "]，请先处理冲突（改名或删除活账号）");
        }
        int updated = goodMapper.restoreById(id);
        if (updated != 1) {
            throw new BusinessException("恢复失败：数据可能被并发修改");
        }
        log.info("账号 [{}] 已从回收站恢复（审计：操作人 admin）", deleted.getUsername());
    }

    /** 活账号列表（MP 方法链：自动过滤 deleted≠0——自动过滤的现场） */
    public List<AccountGood> listAliveGood() {
        return goodMapper.selectList(null);
    }

    // ==================== 错误设计：坑①现场 ====================

    /** 在错误设计的表上删后重建同名——DuplicateKeyException 现场教学 */
    public PitfallDemo demoUniqueIndexPitfall(String username) {
        // 第一次创建
        AccountBad first = new AccountBad();
        first.setUsername(username);
        first.setNickname("第一个");
        first.setDeleted(0);
        first.setCreateTime(LocalDateTime.now());
        badMapper.insert(first);

        // 删除（MP 把 deleted 置 1）
        badMapper.deleteById(first.getId());

        // 重建同名 → uk(username) 冲突！即使 deleted=1 的行也占着 username
        AccountBad second = new AccountBad();
        second.setUsername(username);
        second.setNickname("重建的");
        second.setDeleted(0);
        second.setCreateTime(LocalDateTime.now());
        String outcome;
        try {
            badMapper.insert(second);
            outcome = "插入成功（不应该到这里）";
        } catch (DuplicateKeyException e) {
            outcome = "DuplicateKeyException：uk(username) 冲突——已删行仍占用唯一键。"
                    + "错误设计的表删一次就永远占着这个名字；正确设计 deleted=时间戳 + uk(username,deleted) 则无此问题";
        }
        return new PitfallDemo(username, outcome,
                badMapper.selectAllByUsernameManual(username).size());
    }

    /** 坑②现场：手写 SQL 不自动过滤 deleted——查出了已删数据 */
    public QueryFilterDemo demoAutoFilter() {
        String username = "filter-demo-" + System.currentTimeMillis();
        AccountGood created = createGood(username, "过滤演示");
        // 手动 SQL 查（此时只有 1 条活数据）
        int beforeDelete = goodMapper.selectAllByUsernameManual(username).size();
        deleteGood(created.getId());
        // MP 方法链查：自动过滤 → 0 条
        long mpCount = goodMapper.selectCount(new LambdaQueryWrapper<AccountGood>()
                .eq(AccountGood::getUsername, username));
        // 手写 SQL 查：不带 deleted 条件 → 仍查出 1 条（坑！）
        int manualCount = goodMapper.selectAllByUsernameManual(username).size();
        return new QueryFilterDemo(username, beforeDelete, (int) mpCount, manualCount);
    }

    @Value
    public static class PitfallDemo {
        String username;
        String outcome;
        int totalRowsIncludingDeleted;
    }

    @Value
    public static class QueryFilterDemo {
        String username;
        int beforeDelete;
        int mpMethodChainCount;
        int manualSqlCount;
    }
}
