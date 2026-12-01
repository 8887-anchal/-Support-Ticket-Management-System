package com.Support.Ticket.Management.System.Dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import com.Support.Ticket.Management.System.Entity.TicketPriority;
import com.Support.Ticket.Management.System.Entity.TicketStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class TicketDtos {
    private TicketDtos() {}

    public record TicketRequest(
            @NotBlank @Size(max = 160) String title,
            @NotBlank @Size(max = 10000) String description,
            @NotBlank @Size(max = 80) String category,
            @NotNull TicketPriority priority,
            TicketStatus status,
            @Size(max = 2000) String resolutionNote
    ) {}

    public record AssignmentRequest(Long agentId) {}

    public record CommentRequest(
            @NotBlank @Size(max = 5000) String body,
            Boolean internalNote
    ) {}

    public record UserSummary(Long id, String name, String email) {}

    public record TicketResponse(
            Long id,
            String title,
            String description,
            String category,
            TicketPriority priority,
            TicketStatus status,
            UserSummary createdBy,
            UserSummary assignedAgent,
            Instant dueAt,
            Instant resolvedAt,
            String resolutionNote,
            boolean slaBreached,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record CommentResponse(
            Long id,
            String body,
            boolean internalNote,
            UserSummary author,
            Instant createdAt
    ) {}

    public record ActivityResponse(
            Long id,
            String type,
            String detail,
            UserSummary actor,
            Instant createdAt
    ) {}

    public record TicketPage(
            List<TicketResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {}

    public record DashboardResponse(
            long total,
            long open,
            long inProgress,
            long waiting,
            long resolved,
            long closed,
            long unassigned,
            long assignedToMe,
            long slaBreached,
            Double avgResolutionHours,
            Map<String, Long> byCategory,
            Map<String, Long> byPriority
    ) {}
}
