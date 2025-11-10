package com.OTRAS.DemoProject.Controller;
 
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.OTRAS.DemoProject.DTO.ExamAssignmentDTO;
import com.OTRAS.DemoProject.Service.ExamAssignmentService;

import lombok.RequiredArgsConstructor;
 
@RestController

@RequestMapping("/examAssignment")

@RequiredArgsConstructor

public class ExamAssignmentController {
 
    private final ExamAssignmentService examAssignmentService;
 
    @PostMapping("/assign")

    public ResponseEntity<String> assignSets(@RequestParam Long jobPostId) {

        String result = examAssignmentService.assignSetsToCandidates(jobPostId);

        return ResponseEntity.ok(result);

    }
    
    @GetMapping("/getAssignments")
    public ResponseEntity<List<ExamAssignmentDTO>> getAssignmentsByJobPostId(@RequestParam Long jobPostId) {
        List<ExamAssignmentDTO> assignments = examAssignmentService.getAssignmentsByJobPostId(jobPostId);
        return ResponseEntity.ok(assignments);
    }
    
    @PostMapping("/conductExam")
    public ResponseEntity<?> conductExam(
            @RequestParam String candidateName,
            @RequestParam String examRollNo) {

        Map<String, Object> response = examAssignmentService.conductExam(candidateName, examRollNo);
        if (response == null || response.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "❌ Invalid candidate name or exam roll number"));
        }
        return ResponseEntity.ok(response);
    }
 
    @PostMapping("/submitExam")
    public ResponseEntity<?> submitExam(
            @RequestParam String examRollNo,
            @RequestBody Map<String, String> submittedAnswers) {

        Map<String, Object> response = examAssignmentService.submitExam(examRollNo, submittedAnswers);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/dashboard/summary")
    public ResponseEntity<?> getStatusSummary() {
        return ResponseEntity.ok(examAssignmentService.getExamStatusSummary());
    }

    @GetMapping("/dashboard/details")
    public ResponseEntity<?> getStudentsByStatus(@RequestParam(required = false) String status) {
        return ResponseEntity.ok(examAssignmentService.getStudentsByStatus(status));
    }

    @GetMapping("/dashboard/all")
    public ResponseEntity<?> getFullDashboard() {
        return ResponseEntity.ok(examAssignmentService.getFullDashboard());
    }


}

 