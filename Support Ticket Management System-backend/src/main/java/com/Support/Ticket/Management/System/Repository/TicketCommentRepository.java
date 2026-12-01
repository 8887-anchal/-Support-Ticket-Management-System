package com.Support.Ticket.Management.System.Repository;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import com.Support.Ticket.Management.System.Entity.TicketComment;

public interface TicketCommentRepository extends JpaRepository<TicketComment, Long> {
    @EntityGraph(attributePaths = "author")
    List<TicketComment> findAllByTicketIdOrderByCreatedAtAsc(Long ticketId);

    @EntityGraph(attributePaths = "author")
    List<TicketComment> findAllByTicketIdAndInternalNoteFalseOrderByCreatedAtAsc(Long ticketId);

    void deleteAllByTicketId(Long ticketId);
}
