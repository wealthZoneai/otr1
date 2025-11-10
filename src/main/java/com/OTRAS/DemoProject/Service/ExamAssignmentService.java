package com.OTRAS.DemoProject.Service;

import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.OTRAS.DemoProject.DTO.ExamAssignmentDTO;
import com.OTRAS.DemoProject.Entity.*;
import com.OTRAS.DemoProject.Repository.*;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ExamAssignmentService {

    private final PaymentSuccesfullDataRepository paymentRepo;
    private final QuestionPaperRepository questionPaperRepo;
    private final ExamAssignmentRepository examAssignmentRepo;
    private final QuestionSetRepository questionSetRepo;
    private final ExamResultRepository examResultRepo;

    @Transactional
    public String assignSetsToCandidates(Long jobPostId) {
        List<PaymentSuccesfullData> students = paymentRepo.findStudentsByJobPostId(jobPostId);
        List<QuestionSet> sets = questionSetRepo.findByJobPostId(jobPostId);

        if (students.isEmpty()) return "No students found for JobPost ID: " + jobPostId;
        if (sets.isEmpty()) return " No question sets found for JobPost ID: " + jobPostId;

        int index = 0;
        for (PaymentSuccesfullData student : students) {
            QuestionSet selectedSet = sets.get(index % sets.size());

            ExamAssignment assignment = ExamAssignment.builder()
                    .rollNumber(student.getExamRollNo())
                    .jobPostId(jobPostId)
                    .setName(selectedSet.getSetName())
                    .questionPaperId(selectedSet.getQuestionPaper().getId())
                    .assigned(true)
                    .examStatus("Assigned") 
                    .paymentSuccesfullData(student)
                    .build();

            examAssignmentRepo.save(assignment);
            index++;
        }

        return "Assigned " + sets.size() + " sets to " + students.size() + " students successfully.";
    }

    @Transactional(readOnly = true)
    public List<ExamAssignmentDTO> getAssignmentsByJobPostId(Long jobPostId) {
        return examAssignmentRepo.findByJobPostId(jobPostId)
                .stream()
                .map(assignment -> {
                    PaymentSuccesfullData payment = assignment.getPaymentSuccesfullData();
                    CandidateProfile profile = payment.getCandidateProfile();
                    Candidate candidate = (profile != null) ? profile.getCandidate() : null;

                    return new ExamAssignmentDTO(
                            assignment.getId(),
                            assignment.getRollNumber(),
                            assignment.getJobPostId(),
                            assignment.getSetName(),
                            assignment.getQuestionPaperId(),
                            assignment.isAssigned(),
                            payment.getOtrId(),
                            payment.getPaymentStatus(),
                            payment.getExamRollNo(),
                            candidate != null ? candidate.getFullName() : null,
                            candidate != null ? candidate.getDateOfBirth().toString() : null,
                            candidate != null ? candidate.getGender() : null
                    );
                })
                .collect(Collectors.toList());
    }

    @Transactional
    public Map<String, Object> conductExam(String candidateName, String examRollNo) {
        Optional<ExamAssignment> optionalAssignment = examAssignmentRepo.findByRollNumber(examRollNo);
        if (optionalAssignment.isEmpty()) return null;

        ExamAssignment assignment = optionalAssignment.get();
        PaymentSuccesfullData payment = assignment.getPaymentSuccesfullData();

        CandidateProfile profile = payment.getCandidateProfile();
        if (profile == null || profile.getCandidate() == null) return null;

        if (!profile.getCandidate().getFullName().equalsIgnoreCase(candidateName)) {
            return null;
        }

        ExamResult existingResult = examResultRepo.findByExamRollNo(examRollNo);
        if (existingResult != null) {
            Map<String, Object> restricted = new LinkedHashMap<>();
            restricted.put("examRollNo", examRollNo);
            restricted.put("candidateName", existingResult.getCandidateName());
            restricted.put("message", " You have already completed the exam. Multiple attempts are not allowed.");
            restricted.put("totalQuestions", existingResult.getTotalQuestions());
            restricted.put("correctAnswers", existingResult.getCorrectAnswers());
            restricted.put("wrongAnswers", existingResult.getWrongAnswers());
            restricted.put("percentage", existingResult.getPercentage() + "%");
            return restricted;
        }

        QuestionPaper questionPaper = questionPaperRepo.findById(assignment.getQuestionPaperId()).orElse(null);
        if (questionPaper == null) return null;

        QuestionSet questionSet = questionSetRepo.findByQuestionPaperIdAndSetName(
                questionPaper.getId(),
                assignment.getSetName()
        );
        if (questionSet == null || questionSet.getQuestions() == null) return null;

        if (!"Submitted".equalsIgnoreCase(assignment.getExamStatus())) {
            assignment.setExamStatus("Started");
            examAssignmentRepo.save(assignment);
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("candidateName", profile.getCandidate().getFullName());
        response.put("examRollNo", examRollNo);
        response.put("setName", questionSet.getSetName());
        response.put("paperName", questionPaper.getPaperName());
        response.put("paperId", questionPaper.getId());

        List<Map<String, Object>> questionList = questionSet.getQuestions().stream().map(q -> {
            Map<String, Object> questionMap = new LinkedHashMap<>();
            questionMap.put("id", q.getId());
            questionMap.put("questionText", q.getQuestionText());
            questionMap.put("optionA", q.getOptionA());
            questionMap.put("optionB", q.getOptionB());
            questionMap.put("optionC", q.getOptionC());
            questionMap.put("optionD", q.getOptionD());
            return questionMap;
        }).collect(Collectors.toList());

        response.put("questions", questionList);
        response.put("message", "You can now start your exam.");
        return response;
    }

    @Transactional
    public Map<String, Object> submitExam(String examRollNo, Map<String, String> submittedAnswers) {
        ExamResult existingResult = examResultRepo.findByExamRollNo(examRollNo);
        if (existingResult != null) {
            Map<String, Object> duplicateResponse = new LinkedHashMap<>();
            duplicateResponse.put("examRollNo", examRollNo);
            duplicateResponse.put("candidateName", existingResult.getCandidateName());
            duplicateResponse.put("message", " Exam already submitted. Duplicate submission not allowed.");
            duplicateResponse.put("totalQuestions", existingResult.getTotalQuestions());
            duplicateResponse.put("correctAnswers", existingResult.getCorrectAnswers());
            duplicateResponse.put("wrongAnswers", existingResult.getWrongAnswers());
            duplicateResponse.put("percentage", existingResult.getPercentage() + "%");
            return duplicateResponse;
        }

        Optional<ExamAssignment> optionalAssignment = examAssignmentRepo.findByRollNumber(examRollNo);
        if (optionalAssignment.isEmpty()) return Map.of("error", "Invalid exam roll number");

        ExamAssignment assignment = optionalAssignment.get();
        QuestionPaper questionPaper = questionPaperRepo.findById(assignment.getQuestionPaperId()).orElse(null);
        if (questionPaper == null) return Map.of("error", "Question paper not found for this assignment");

        QuestionSet questionSet = questionSetRepo.findByQuestionPaperIdAndSetName(
                questionPaper.getId(),
                assignment.getSetName()
        );
        if (questionSet == null || questionSet.getQuestions() == null)
            return Map.of("error", "No questions found for assigned set");

        // Calculate result
        int total = questionSet.getQuestions().size();
        int correct = 0;
        for (Question q : questionSet.getQuestions()) {
            String selected = submittedAnswers.get(String.valueOf(q.getId()));
            if (selected != null && selected.equalsIgnoreCase(q.getCorrectAnswer())) {
                correct++;
            }
        }

        int wrong = total - correct;
        double percentage = ((double) correct / total) * 100;

        ExamResult result = ExamResult.builder()
                .examRollNo(examRollNo)
                .candidateName(assignment.getPaymentSuccesfullData().getCandidateProfile().getCandidate().getFullName())
                .setName(assignment.getSetName())
                .questionPaperId(questionPaper.getId())
                .totalQuestions(total)
                .correctAnswers(correct)
                .wrongAnswers(wrong)
                .percentage(percentage)
                .examAssignment(assignment)
                .build();
        examResultRepo.save(result);

        assignment.setExamStatus("Submitted");
        examAssignmentRepo.save(assignment);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("examRollNo", examRollNo);
        response.put("candidateName", result.getCandidateName());
        response.put("setName", result.getSetName());
        response.put("totalQuestions", total);
        response.put("correctAnswers", correct);
        response.put("wrongAnswers", wrong);
        response.put("percentage", percentage + "%");
        response.put("message", "Exam submitted successfully");
        return response;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getDashboardData() {
        List<ExamAssignment> assignments = examAssignmentRepo.findAll();

        return assignments.stream().map(a -> {
            CandidateProfile profile = a.getPaymentSuccesfullData().getCandidateProfile();
            String candidateName = profile != null ? profile.getCandidate().getFullName() : "N/A";

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("candidateName", candidateName);
            row.put("examRollNo", a.getRollNumber());
            row.put("setName", a.getSetName());
            row.put("jobPostId", a.getJobPostId());
            row.put("examStatus", a.getExamStatus());
            return row;
        }).collect(Collectors.toList());
    }

@Transactional(readOnly = true)
public Map<String, Object> getExamStatusSummary() {
    Map<String, Object> summary = new LinkedHashMap<>();

    List<ExamAssignment> all = examAssignmentRepo.findAll();

    long assignedCount = all.stream().filter(a -> "Assigned".equalsIgnoreCase(a.getExamStatus())).count();
    long startedCount = all.stream().filter(a -> "Started".equalsIgnoreCase(a.getExamStatus())).count();
    long submittedCount = all.stream().filter(a -> "Submitted".equalsIgnoreCase(a.getExamStatus())).count();
    long paymentCount = all.stream().filter(a -> "SUCCESS".equalsIgnoreCase(a.getExamStatus())).count();

    summary.put("Payment Successful", paymentCount);
    summary.put("Assigned", assignedCount);
    summary.put("Started", startedCount);
    summary.put("Submitted", submittedCount);
    summary.put("Total Students", all.size());

    return summary;
}

@Transactional(readOnly = true)
public List<Map<String, Object>> getStudentsByStatus(String status) {
    List<ExamAssignment> list;

    if (status == null || status.isEmpty() || "All".equalsIgnoreCase(status)) {
        list = examAssignmentRepo.findAll();
    } else {
        list = examAssignmentRepo.findAll().stream()
                .filter(a -> status.equalsIgnoreCase(a.getExamStatus()))
                .collect(Collectors.toList());
    }

    return list.stream().map(a -> {
        CandidateProfile profile = a.getPaymentSuccesfullData().getCandidateProfile();
        String candidateName = profile != null ? profile.getCandidate().getFullName() : "N/A";

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("candidateName", candidateName);
        row.put("examRollNo", a.getRollNumber());
        row.put("setName", a.getSetName());
        row.put("jobPostId", a.getJobPostId());
        row.put("examStatus", a.getExamStatus());
        row.put("paymentStatus", a.getPaymentSuccesfullData().getPaymentStatus());
        return row;
    }).collect(Collectors.toList());
}

@Transactional(readOnly = true)
public Map<String, Object> getFullDashboard() {
    Map<String, Object> dashboard = new LinkedHashMap<>();
    dashboard.put("summary", getExamStatusSummary());
    dashboard.put("students", getStudentsByStatus("All"));
    return dashboard;
}

}
