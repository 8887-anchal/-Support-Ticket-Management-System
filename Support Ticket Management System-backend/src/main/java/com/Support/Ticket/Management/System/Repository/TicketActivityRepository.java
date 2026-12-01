package com.Support.Ticket.Management.System.Repository;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import com.Support.Ticket.Management.System.Entity.TicketActivity;

public interface TicketActivityRepository extends JpaRepository<TicketActivity, Long> {
    @EntityGraph(attributePaths = "actor")
    List<TicketActivity> findAllByTicketIdOrderByCreatedAtAsc(Long ticketId);

    @EntityGraph(attributePaths = "actor")
    List<TicketActivity> findAllByTicketIdAndInternalOnlyFalseOrderByCreatedAtAsc(Long ticketId);

    void deleteAllByTicketId(Long ticketId);
}
