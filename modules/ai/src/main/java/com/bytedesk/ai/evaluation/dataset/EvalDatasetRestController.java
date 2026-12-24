package com.bytedesk.ai.evaluation.dataset;

import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.ai.robot.RobotPermissions;
import com.bytedesk.core.utils.JsonResult;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/eval/datasets")
@RequiredArgsConstructor
public class EvalDatasetRestController {

    private final EvalDatasetService datasetService;

    @PreAuthorize(RobotPermissions.HAS_ROBOT_READ)
    @GetMapping("/query/org")
    public ResponseEntity<?> queryByOrg(EvalDatasetRequest request) {
        Page<EvalDatasetResponse> datasets = datasetService.queryByOrg(request);
        return ResponseEntity.ok(JsonResult.success(datasets));
    }

    @PreAuthorize(RobotPermissions.HAS_ROBOT_READ)
    @GetMapping("/query/uid")
    public ResponseEntity<?> queryByUid(EvalDatasetRequest request) {
        return ResponseEntity.ok(JsonResult.success(datasetService.queryByUid(request)));
    }

    @PreAuthorize(RobotPermissions.HAS_ROBOT_CREATE)
    @PostMapping("/create")
    public ResponseEntity<?> create(@RequestBody EvalDatasetRequest request) {
        return ResponseEntity.ok(JsonResult.success(datasetService.create(request)));
    }

    @PreAuthorize(RobotPermissions.HAS_ROBOT_UPDATE)
    @PostMapping("/update")
    public ResponseEntity<?> update(@RequestBody EvalDatasetRequest request) {
        return ResponseEntity.ok(JsonResult.success(datasetService.update(request)));
    }

    @PreAuthorize(RobotPermissions.HAS_ROBOT_DELETE)
    @PostMapping("/delete")
    public ResponseEntity<?> delete(@RequestBody EvalDatasetRequest request) {
        datasetService.delete(request);
        return ResponseEntity.ok(JsonResult.success());
    }

    @PreAuthorize(RobotPermissions.HAS_ROBOT_CREATE)
    @PostMapping("/versions/create")
    public ResponseEntity<?> createVersion(@RequestBody EvalDatasetRequest request) {
        return ResponseEntity.ok(JsonResult.success(datasetService.createVersion(request)));
    }

    @PreAuthorize(RobotPermissions.HAS_ROBOT_UPDATE)
    @PostMapping("/versions/update/tasks")
    public ResponseEntity<?> updateTasks(@RequestBody EvalDatasetRequest request) {
        return ResponseEntity.ok(JsonResult.success(datasetService.updateTasks(request)));
    }

    @PreAuthorize(RobotPermissions.HAS_ROBOT_UPDATE)
    @PostMapping("/versions/publish")
    public ResponseEntity<?> publishVersion(@RequestBody EvalDatasetRequest request) {
        return ResponseEntity.ok(JsonResult.success(datasetService.publishVersion(request)));
    }
}
