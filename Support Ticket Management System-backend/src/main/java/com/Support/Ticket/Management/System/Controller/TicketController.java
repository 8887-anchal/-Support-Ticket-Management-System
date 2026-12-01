package com.Support.Ticket.Management.System.Controller;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import com.Support.Ticket.Management.System.Dto.TicketDtos.ActivityResponse;
import com.Support.Ticket.Management.System.Dto.TicketDtos.AssignmentRequest;
import com.Support.Ticket.Management.System.Dto.TicketDtos.CommentRequest;
import com.Support.Ticket.Management.System.Dto.TicketDtos.CommentResponse;
import com.Support.Ticket.Management.System.Dto.TicketDtos.DashboardResponse;
import com.Support.Ticket.Management.System.Dto.TicketDtos.TicketPage;
import com.Support.Ticket.Management.System.Dto.TicketDtos.TicketRequest;
import com.Support.Ticket.Management.System.Dto.TicketDtos.TicketResponse;
import com.Support.Ticket.Management.System.Dto.TicketDtos.UserSummary;
import com.Support.Ticket.Management.System.Entity.AppUser;
import com.Support.Ticket.Management.System.Entity.TicketActivity;
import com.Support.Ticket.Management.System.Entity.TicketComment;
import com.Support.Ticket.Management.System.Entity.TicketDetail;
import com.Support.Ticket.Management.System.Service.TicketService;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class TicketController {
    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @GetMapping("/tickets")
    public TicketPage list(@AuthenticationPrincipal AppUser actor,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Boolean assignedToMe,
            @RequestParam(required = false) Boolean unassigned,
            @RequestParam(required = false) Boolean slaBreached,
            @RequestParam(defaultValue = "updatedAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Page<TicketDetail> result = ticketService.list(actor, q, status, priority, category,
                assignedToMe, unassigned, slaBreached, sortBy, sortDir, page, size);
        return new TicketPage(result.getContent().stream().map(this::ticketResponse).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    @GetMapping(path = "/tickets/export", produces = "text/csv")
    @PreAuthorize("hasRole('AGENT')")
    public ResponseEntity<byte[]> exportCsv(@AuthenticationPrincipal AppUser actor,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Boolean assignedToMe,
            @RequestParam(required = false) Boolean unassigned,
            @RequestParam(required = false) Boolean slaBreached) {
        String csv = ticketService.exportCsv(actor, q, status, priority, category, assignedToMe, unassigned, slaBreached);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment().filename("support-tickets.csv").build());
        return new ResponseEntity<>(csv.getBytes(StandardCharsets.UTF_8), headers, HttpStatus.OK);
    }

    @PostMapping("/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    public TicketResponse create(@Valid @RequestBody TicketRequest request, @AuthenticationPrincipal AppUser actor) {
        return ticketResponse(ticketService.create(request.title(), request.description(),
                request.category(), request.priority(), actor));
    }

    @GetMapping("/tickets/{id}")
    public TicketResponse get(@PathVariable Long id, @AuthenticationPrincipal AppUser actor) {
        return ticketResponse(ticketService.get(id, actor));
    }

    @PutMapping("/tickets/{id}")
    public TicketResponse update(@PathVariable Long id, @Valid @RequestBody TicketRequest request,
            @AuthenticationPrincipal AppUser actor) {
        return ticketResponse(ticketService.update(id, request.title(), request.description(),
                request.category(), request.priority(), request.status(), request.resolutionNote(), actor));
    }

    @DeleteMapping("/tickets/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal AppUser actor) {
        ticketService.delete(id, actor);
    }

    @PutMapping("/tickets/{id}/assignment")
    @PreAuthorize("hasRole('AGENT')")
    public TicketResponse assign(@PathVariable Long id,
            @RequestBody(required = false) AssignmentRequest request,
            @AuthenticationPrincipal AppUser actor) {
        Long agentId = request == null ? null : request.agentId();
        return ticketResponse(ticketService.assign(id, agentId, actor));
    }

    @GetMapping("/tickets/{id}/comments")
    public List<CommentResponse> comments(@PathVariable Long id, @AuthenticationPrincipal AppUser actor) {
        return ticketService.getComments(id, actor).stream().map(this::commentResponse).toList();
    }

    @PostMapping("/tickets/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse addComment(@PathVariable Long id, @Valid @RequestBody CommentRequest request,
            @AuthenticationPrincipal AppUser actor) {
        boolean internalNote = Boolean.TRUE.equals(request.internalNote());
        return commentResponse(ticketService.addComment(id, request.body(), internalNote, actor));
    }

    @GetMapping("/tickets/{id}/activity")
    public List<ActivityResponse> activity(@PathVariable Long id, @AuthenticationPrincipal AppUser actor) {
        return ticketService.getActivity(id, actor).stream().map(this::activityResponse).toList();
    }

    @GetMapping("/dashboard")
    public DashboardResponse dashboard(@AuthenticationPrincipal AppUser actor) {
        return ticketService.dashboard(actor);
    }

    @GetMapping("/agents")
    @PreAuthorize("hasRole('AGENT')")
    public List<UserSummary> agents(@AuthenticationPrincipal AppUser actor) {
        return ticketService.agents(actor).stream().map(this::userSummary).toList();
    }

    private TicketResponse ticketResponse(TicketDetail ticket) {
        return new TicketResponse(
                ticket.getId(),
                ticket.getTitle(),
                ticket.getDescription(),
                ticket.getCategory(),
                ticket.getPriority(),
                ticket.getStatus(),
                userSummary(ticket.getCreatedBy()),
                ticket.getAssignedAgent() == null ? null : userSummary(ticket.getAssignedAgent()),
                ticket.getDueAt(),
                ticket.getResolvedAt(),
                ticket.getResolutionNote(),
                TicketService.isSlaBreached(ticket),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt()
        );
    }

    private UserSummary userSummary(AppUser user) {
        return new UserSummary(user.getId(), user.getName(), user.getEmail());
    }

    private CommentResponse commentResponse(TicketComment comment) {
        return new CommentResponse(comment.getId(), comment.getBody(), comment.isInternalNote(),
                userSummary(comment.getAuthor()), comment.getCreatedAt());
    }

    private ActivityResponse activityResponse(TicketActivity activity) {
        return new ActivityResponse(activity.getId(), activity.getType(), activity.getDetail(),
                userSummary(activity.getActor()), activity.getCreatedAt());
    }
}
