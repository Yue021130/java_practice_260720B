package com.example.ldp.controller;

import com.example.ldp.common.Result;
import com.example.ldp.entity.AccountGood;
import com.example.ldp.service.AccountLabService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 逻辑删除三大坑实验接口。
 */
@Tag(name = "逻辑删除实验室")
@RestController
@RequestMapping("/api/account")
public class AccountLabController {

    private final AccountLabService labService;

    public AccountLabController(AccountLabService labService) {
        this.labService = labService;
    }

    @Operation(summary = "活账号列表（MP 方法链自动过滤 deleted）")
    @GetMapping("/list")
    public Result<List<AccountGood>> list() {
        return Result.ok(labService.listAliveGood());
    }

    @Operation(summary = "创建账号（时间戳删除法设计）")
    @PostMapping("/create")
    public Result<AccountGood> create(@RequestParam String username,
                                      @RequestParam(defaultValue = "") String nickname) {
        return Result.ok(labService.createGood(username, nickname));
    }

    @Operation(summary = "逻辑删除（deleted=毫秒时间戳，唯一索引不冲突）")
    @PostMapping("/{id}/delete")
    public Result<String> delete(@PathVariable Long id) {
        labService.deleteGood(id);
        return Result.ok("已删除（deleted=时间戳）");
    }

    @Operation(summary = "回收站（手写 SQL——MP 方法链查不到已删数据）")
    @GetMapping("/recycle-bin")
    public Result<List<AccountGood>> recycleBin() {
        return Result.ok(labService.recycleBin());
    }

    @Operation(summary = "恢复账号（先校验同名冲突，坑③）")
    @PostMapping("/{id}/restore")
    public Result<String> restore(@PathVariable Long id) {
        labService.restoreGood(id);
        return Result.ok("已恢复");
    }

    @Operation(summary = "坑①演示：错误设计的表删后重建同名 → 唯一索引冲突")
    @PostMapping("/demo/unique-index-pitfall")
    public Result<AccountLabService.PitfallDemo> demoUniqueIndex(
            @RequestParam(defaultValue = "zhangsan") String username) {
        return Result.ok(labService.demoUniqueIndexPitfall(username + "-" + System.currentTimeMillis()));
    }

    @Operation(summary = "坑②演示：手写 SQL 不自动过滤 deleted，查出已删数据")
    @PostMapping("/demo/auto-filter")
    public Result<AccountLabService.QueryFilterDemo> demoAutoFilter() {
        return Result.ok(labService.demoAutoFilter());
    }
}
