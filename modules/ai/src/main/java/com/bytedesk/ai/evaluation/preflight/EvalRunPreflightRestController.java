package com.bytedesk.ai.evaluation.preflight;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.ai.evaluation.dataset.EvalDatasetRequest;
import com.bytedesk.ai.robot.RobotPermissions;
import com.bytedesk.core.utils.JsonResult;

import lombok.RequiredArgsConstructor;

/**
 * 评测运行前预检。只读：不创建运行、不调用模型、不执行工具。
 */
@RestController
@RequestMapping("/api/v1/eval")
@RequiredArgsConstructor
public class EvalRunPreflightRestController {

    private final EvalRunPreflightService preflightService;

    @PreAuthorize(RobotPermissions.HAS_ROBOT_READ)
    @GetMapping("/runs/preflight")
    public ResponseEntity<?> preflight(EvalDatasetRequest request) {
        return ResponseEntity.ok(JsonResult.success(preflightService.preflight(request)));
    }
}
