package org.datahive.model;

import java.time.LocalDateTime;

public final class SupportRequest {
    private final long id;
    private final String referenceCode;
    private final String requesterName;
    private final String requesterEmail;
    private final String category;
    private final String subject;
    private final String message;
    private final String status;
    private final LocalDateTime createdAt;

    public SupportRequest(long id, String referenceCode, String requesterName, String requesterEmail,
                          String category, String subject, String message, String status,
                          LocalDateTime createdAt) {
        this.id = id;
        this.referenceCode = referenceCode;
        this.requesterName = requesterName;
        this.requesterEmail = requesterEmail;
        this.category = category;
        this.subject = subject;
        this.message = message;
        this.status = status;
        this.createdAt = createdAt;
    }

    public long getId() { return id; }
    public String getReferenceCode() { return referenceCode; }
    public String getRequesterName() { return requesterName; }
    public String getRequesterEmail() { return requesterEmail; }
    public String getCategory() { return category; }
    public String getSubject() { return subject; }
    public String getMessage() { return message; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public String getCategoryLabel() {
        return switch (category) {
            case "ACCOUNT" -> "Account access";
            case "DATASETS" -> "Datasets and uploads";
            case "EXPERIMENTS" -> "Experiments and results";
            case "BILLING" -> "Resources and usage";
            default -> "Feedback and improvement ideas";
        };
    }
}
