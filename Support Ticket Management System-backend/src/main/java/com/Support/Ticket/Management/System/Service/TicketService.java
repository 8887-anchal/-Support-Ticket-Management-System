package com.Support.Ticket.Management.System.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.Support.Ticket.Management.System.Dto.TicketDtos.DashboardResponse;
import com.Support.Ticket.Management.System.Entity.AppRole;
import com.Support.Ticket.Management.System.Entity.AppUser;
import com.Support.Ticket.Management.System.Entity.TicketActivity;
import com.Support.Ticket.Management.System.Entity.TicketComment;
import com.Support.Ticket.Management.System.Entity.TicketDetail;
import com.Support.Ticket.Management.System.Entity.TicketPriority;
import com.Support.Ticket.Management.System.Entity.TicketStatus;
import com.Support.Ticket.Management.System.Repository.TicketActivityRepository;
import com.Support.Ticket.Management.System.Repository.TicketCommentRepository;
import com.Support.Ticket.Management.System.Repository.TicketRepository;
import com.Support.Ticket.Management.System.Repository.UserRepository;
import jakarta.persistence.criteria.Predicate;

@Service
public class TicketService {
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("updatedAt", "createdAt", "priority", "status", "dueAt");
    private static final List<TicketStatus> TERMINAL_STATUSES = List.of(TicketStatus.RESOLVED, TicketStatus.CLOSED);

    private final TicketRepository tickets;
    private final UserRepository users;
    private final TicketCommentRepository comments;
    private final TicketActivityRepository activities;

    public TicketService(TicketRepository tickets, UserRepository users, TicketCommentRepository comments,
            TicketActivityRepository activities) {
        this.tickets = tickets;
        this.users = users;
        this.comments = comments;
        this.activities = activities;
    }

    public Page<TicketDetail> list(AppUser actor, String query, String status, String priority, String category,
            Boolean assignedToMe, Boolean unassigned, Boolean slaBreached, String sortBy, String sortDir,
            int page, int size) {
        int safeSize = Math.clamp(size, 1, 100);
        String resolvedSort = (sortBy != null && ALLOWED_SORT_FIELDS.contains(sortBy)) ? sortBy : "updatedAt";
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by(direction, resolvedSort));
        Specification<TicketDetail> spec = buildSpecification(actor, query, status, priority, category,
                assignedToMe, unassigned, slaBreached);
        return tickets.findAll(spec, pageable);
    }

    public TicketDetail get(Long id, AppUser actor) {
        TicketDetail ticket = tickets.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found"));
        ensureVisible(ticket, actor);
        return ticket;
    }

    @Transactional
    public TicketDetail create(String title, String description, String category, TicketPriority priority, AppUser actor) {
        TicketPriority resolvedPriority = priority == null ? TicketPriority.MEDIUM : priority;
        TicketDetail ticket = new TicketDetail();
        ticket.setTitle(title.trim());
        ticket.setDescription(description.trim());
        ticket.setCategory(category.trim());
        ticket.setPriority(resolvedPriority);
        ticket.setStatus(TicketStatus.OPEN);
        ticket.setCreatedBy(actor);
        ticket.setDueAt(computeDueAt(Instant.now(), resolvedPriority));
        ticket = tickets.save(ticket);
        log(ticket, actor, "CREATED", "Created this ticket", false);
        return ticket;
    }

    @Transactional
    public TicketDetail update(Long id, String title, String description, String category, TicketPriority priority,
            TicketStatus status, String resolutionNote, AppUser actor) {
        TicketDetail ticket = get(id, actor);
        boolean isAgent = actor.getRole() == AppRole.AGENT;
        if (!isAgent && !ticket.getCreatedBy().getId().equals(actor.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (!isAgent && status != null && status != ticket.getStatus()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only agents can change ticket status");
        }
        if (!isAgent && TERMINAL_STATUSES.contains(ticket.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Resolved or closed tickets cannot be edited");
        }

        String nextTitle = title.trim();
        String nextDescription = description.trim();
        String nextCategory = category.trim();
        boolean detailsChanged = !Objects.equals(ticket.getTitle(), nextTitle)
                || !Objects.equals(ticket.getDescription(), nextDescription)
                || !Objects.equals(ticket.getCategory(), nextCategory);

        ticket.setTitle(nextTitle);
        ticket.setDescription(nextDescription);
        ticket.setCategory(nextCategory);

        if (detailsChanged) {
            log(ticket, actor, "UPDATED", "Updated ticket details", false);
        }

        if (priority != null && priority != ticket.getPriority()) {
            TicketPriority previous = ticket.getPriority();
            ticket.setPriority(priority);
            Instant base = ticket.getCreatedAt() != null ? ticket.getCreatedAt() : Instant.now();
            ticket.setDueAt(computeDueAt(base, priority));
            log(ticket, actor, "PRIORITY_CHANGED",
                    "Changed priority from " + previous.name() + " to " + priority.name(), false);
        }

        if (isAgent && resolutionNote != null) {
            String trimmedNote = resolutionNote.trim();
            ticket.setResolutionNote(trimmedNote.isEmpty() ? null : trimmedNote);
        }

        if (status != null && status != ticket.getStatus()) {
            String previous = ticket.getStatus().name();
            ticket.setStatus(status);
            if (TERMINAL_STATUSES.contains(status)) {
                if (ticket.getResolvedAt() == null) {
                    ticket.setResolvedAt(Instant.now());
                }
            } else {
                ticket.setResolvedAt(null);
            }
            log(ticket, actor, "STATUS_CHANGED", "Changed status from " + previous + " to " + status.name(), false);
        }

        return tickets.save(ticket);
    }

    @Transactional
    public void delete(Long id, AppUser actor) {
        TicketDetail ticket = get(id, actor);
        if (actor.getRole() != AppRole.AGENT
                && (!ticket.getCreatedBy().getId().equals(actor.getId()) || ticket.getStatus() != TicketStatus.OPEN)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only agents or the ticket owner of an open ticket can delete it");
        }
        activities.deleteAllByTicketId(id);
        comments.deleteAllByTicketId(id);
        tickets.delete(ticket);
    }

    @Transactional
    public TicketDetail assign(Long id, Long agentId, AppUser actor) {
        requireAgent(actor);
        TicketDetail ticket = get(id, actor);
        AppUser assignee = agentId == null ? null
                : users.findById(agentId)
                        .filter(user -> user.getRole() == AppRole.AGENT)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assignee must be an agent"));
        ticket.setAssignedAgent(assignee);
        log(ticket, actor, "ASSIGNED",
                assignee == null ? "Removed ticket assignment" : "Assigned to " + assignee.getName(), false);
        return tickets.save(ticket);
    }

    @Transactional
    public TicketComment addComment(Long id, String body, boolean internalNote, AppUser actor) {
        if (internalNote && actor.getRole() != AppRole.AGENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only agents can post internal notes");
        }
        TicketDetail ticket = get(id, actor);
        TicketComment comment = new TicketComment();
        comment.setTicket(ticket);
        comment.setAuthor(actor);
        comment.setBody(body.trim());
        comment.setInternalNote(internalNote);
        comment = comments.save(comment);
        log(ticket, actor, internalNote ? "INTERNAL_NOTE" : "COMMENTED",
                internalNote ? "Added an internal agent note" : "Added a reply", internalNote);
        return comment;
    }

    public List<TicketComment> getComments(Long id, AppUser actor) {
        get(id, actor);
        if (actor.getRole() == AppRole.AGENT) {
            return comments.findAllByTicketIdOrderByCreatedAtAsc(id);
        }
        return comments.findAllByTicketIdAndInternalNoteFalseOrderByCreatedAtAsc(id);
    }

    public List<TicketActivity> getActivity(Long id, AppUser actor) {
        get(id, actor);
        if (actor.getRole() == AppRole.AGENT) {
            return activities.findAllByTicketIdOrderByCreatedAtAsc(id);
        }
        return activities.findAllByTicketIdAndInternalOnlyFalseOrderByCreatedAtAsc(id);
    }

    public List<AppUser> agents(AppUser actor) {
        requireAgent(actor);
        return users.findAllByRoleOrderByNameAsc(AppRole.AGENT);
    }

    public DashboardResponse dashboard(AppUser actor) {
        Instant now = Instant.now();
        if (actor.getRole() == AppRole.AGENT) {
            long total = tickets.count();
            long open = tickets.countByStatus(TicketStatus.OPEN);
            long inProgress = tickets.countByStatus(TicketStatus.IN_PROGRESS);
            long waiting = tickets.countByStatus(TicketStatus.WAITING);
            long resolved = tickets.countByStatus(TicketStatus.RESOLVED);
            long closed = tickets.countByStatus(TicketStatus.CLOSED);
            long unassigned = tickets.countByAssignedAgentIsNull();
            long assignedToMe = tickets.countByAssignedAgentId(actor.getId());
            long slaBreached = tickets.countByDueAtBeforeAndStatusNotIn(now, TERMINAL_STATUSES);
            Double avgHours = averageResolutionHours(tickets.findResolutionTimestamps());
            return new DashboardResponse(total, open, inProgress, waiting, resolved, closed,
                    unassigned, assignedToMe, slaBreached, avgHours,
                    toCategoryMap(tickets.countGroupedByCategory()),
                    toPriorityMap(tickets.countGroupedByPriority()));
        }

        Long userId = actor.getId();
        long total = tickets.countByCreatedById(userId);
        long open = tickets.countByCreatedByIdAndStatus(userId, TicketStatus.OPEN);
        long inProgress = tickets.countByCreatedByIdAndStatus(userId, TicketStatus.IN_PROGRESS);
        long waiting = tickets.countByCreatedByIdAndStatus(userId, TicketStatus.WAITING);
        long resolved = tickets.countByCreatedByIdAndStatus(userId, TicketStatus.RESOLVED);
        long closed = tickets.countByCreatedByIdAndStatus(userId, TicketStatus.CLOSED);
        long slaBreached = tickets.countByCreatedByIdAndDueAtBeforeAndStatusNotIn(userId, now, TERMINAL_STATUSES);
        Double avgHours = averageResolutionHours(tickets.findResolutionTimestampsForUser(userId));
        return new DashboardResponse(total, open, inProgress, waiting, resolved, closed,
                0L, 0L, slaBreached, avgHours,
                toCategoryMap(tickets.countGroupedByCategoryForUser(userId)),
                toPriorityMap(tickets.countGroupedByPriorityForUser(userId)));
    }

    public String exportCsv(AppUser actor, String query, String status, String priority, String category,
            Boolean assignedToMe, Boolean unassigned, Boolean slaBreached) {
        requireAgent(actor);
        Specification<TicketDetail> spec = buildSpecification(actor, query, status, priority, category,
                assignedToMe, unassigned, slaBreached);
        List<TicketDetail> rows = tickets.findAll(spec);
        StringBuilder csv = new StringBuilder();
        csv.append("ID,Title,Category,Priority,Status,Requester,Assigned Agent,Due At,Created At,Updated At\n");
        for (TicketDetail ticket : rows) {
            csv.append(ticket.getId()).append(',')
                    .append(csvCell(ticket.getTitle())).append(',')
                    .append(csvCell(ticket.getCategory())).append(',')
                    .append(csvCell(ticket.getPriority().name())).append(',')
                    .append(csvCell(ticket.getStatus().name())).append(',')
                    .append(csvCell(ticket.getCreatedBy().getName())).append(',')
                    .append(csvCell(ticket.getAssignedAgent() != null ? ticket.getAssignedAgent().getName() : "Unassigned")).append(',')
                    .append(csvCell(ticket.getDueAt() != null ? ticket.getDueAt().toString() : "")).append(',')
                    .append(csvCell(ticket.getCreatedAt().toString())).append(',')
                    .append(csvCell(ticket.getUpdatedAt().toString()))
                    .append('\n');
        }
        return csv.toString();
    }

    public static boolean isSlaBreached(TicketDetail ticket) {
        return ticket.getDueAt() != null
                && !TERMINAL_STATUSES.contains(ticket.getStatus())
                && Instant.now().isAfter(ticket.getDueAt());
    }

    private Specification<TicketDetail> buildSpecification(AppUser actor, String query, String status, String priority,
            String category, Boolean assignedToMe, Boolean unassigned, Boolean slaBreached) {
        return (root, criteria, builder) -> {
            var predicates = new ArrayList<Predicate>();
            if (actor.getRole() == AppRole.USER) {
                predicates.add(builder.equal(root.get("createdBy").get("id"), actor.getId()));
            } else {
                if (Boolean.TRUE.equals(assignedToMe)) {
                    predicates.add(builder.equal(root.get("assignedAgent").get("id"), actor.getId()));
                }
                if (Boolean.TRUE.equals(unassigned)) {
                    predicates.add(builder.isNull(root.get("assignedAgent")));
                }
            }
            if (Boolean.TRUE.equals(slaBreached)) {
                predicates.add(builder.isNotNull(root.get("dueAt")));
                predicates.add(builder.lessThan(root.get("dueAt"), Instant.now()));
                predicates.add(builder.not(root.get("status").in(TERMINAL_STATUSES)));
            }
            if (query != null && !query.isBlank()) {
                String escaped = query.trim().toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_");
                String pattern = "%" + escaped + "%";
                predicates.add(builder.or(
                        builder.like(builder.lower(root.get("title")), pattern, '\\'),
                        builder.like(builder.lower(root.get("description")), pattern, '\\')));
            }
            if (status != null && !status.isBlank()) {
                predicates.add(builder.equal(root.get("status"), enumValue(TicketStatus.class, status)));
            }
            if (priority != null && !priority.isBlank()) {
                predicates.add(builder.equal(root.get("priority"), enumValue(TicketPriority.class, priority)));
            }
            if (category != null && !category.isBlank()) {
                predicates.add(builder.equal(builder.lower(root.get("category")), category.trim().toLowerCase(Locale.ROOT)));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Instant computeDueAt(Instant base, TicketPriority priority) {
        long hours = switch (priority) {
            case URGENT -> 4L;
            case HIGH -> 24L;
            case MEDIUM -> 72L;
            case LOW -> 168L;
        };
        return base.plus(hours, ChronoUnit.HOURS);
    }

    private Map<String, Long> toCategoryMap(List<Object[]> rows) {
        Map<String, Long> map = new LinkedHashMap<>();
        for (Object[] row : rows) {
            map.put((String) row[0], ((Number) row[1]).longValue());
        }
        return map;
    }

    private Map<String, Long> toPriorityMap(List<Object[]> rows) {
        Map<TicketPriority, Long> ordered = new EnumMap<>(TicketPriority.class);
        for (TicketPriority p : TicketPriority.values()) {
            ordered.put(p, 0L);
        }
        for (Object[] row : rows) {
            ordered.put((TicketPriority) row[0], ((Number) row[1]).longValue());
        }
        Map<String, Long> result = new LinkedHashMap<>();
        ordered.forEach((k, v) -> result.put(k.name(), v));
        return result;
    }

    private Double averageResolutionHours(List<Object[]> timestamps) {
        if (timestamps.isEmpty()) return null;
        double totalHours = 0.0;
        int count = 0;
        for (Object[] pair : timestamps) {
            Instant created = (Instant) pair[0];
            Instant resolved = (Instant) pair[1];
            if (created != null && resolved != null && !resolved.isBefore(created)) {
                totalHours += Duration.between(created, resolved).toMinutes() / 60.0;
                count++;
            }
        }
        if (count == 0) return null;
        return Math.round((totalHours / count) * 10.0) / 10.0;
    }

    private String csvCell(String raw) {
        String value = raw == null ? "" : raw;
        if (!value.isEmpty()) {
            char first = value.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                value = "'" + value;
            }
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private void ensureVisible(TicketDetail ticket, AppUser actor) {
        if (actor.getRole() == AppRole.USER && !ticket.getCreatedBy().getId().equals(actor.getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found");
        }
    }

    private void requireAgent(AppUser actor) {
        if (actor.getRole() != AppRole.AGENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    private void log(TicketDetail ticket, AppUser actor, String type, String detail, boolean internalOnly) {
        TicketActivity activity = new TicketActivity();
        activity.setTicket(ticket);
        activity.setActor(actor);
        activity.setType(type);
        activity.setDetail(detail);
        activity.setInternalOnly(internalOnly);
        activities.save(activity);
    }

    private <T extends Enum<T>> T enumValue(Class<T> type, String value) {
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid " + type.getSimpleName());
        }
    }
}
