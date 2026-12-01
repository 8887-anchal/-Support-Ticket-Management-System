package com.Support.Ticket.Management.System.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.Support.Ticket.Management.System.Entity.TicketDetail;
import com.Support.Ticket.Management.System.Entity.TicketStatus;

public interface TicketRepository extends JpaRepository<TicketDetail, Long>, JpaSpecificationExecutor<TicketDetail> {
    @Override
    @EntityGraph(attributePaths = {"createdBy", "assignedAgent"})
    Optional<TicketDetail> findById(Long id);

    @Override
    @EntityGraph(attributePaths = {"createdBy", "assignedAgent"})
    Page<TicketDetail> findAll(Specification<TicketDetail> specification, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"createdBy", "assignedAgent"})
    List<TicketDetail> findAll(Specification<TicketDetail> specification);

    long countByStatus(TicketStatus status);
    long countByAssignedAgentIsNull();
    long countByAssignedAgentId(Long userId);
    long countByCreatedById(Long userId);
    long countByCreatedByIdAndStatus(Long userId, TicketStatus status);
    long countByAssignedAgentIdAndStatus(Long userId, TicketStatus status);

    long countByDueAtBeforeAndStatusNotIn(Instant now, Collection<TicketStatus> excludedStatuses);
    long countByCreatedByIdAndDueAtBeforeAndStatusNotIn(Long userId, Instant now, Collection<TicketStatus> excludedStatuses);

    @Query("SELECT t.category, COUNT(t) FROM TicketDetail t GROUP BY t.category")
    List<Object[]> countGroupedByCategory();

    @Query("SELECT t.category, COUNT(t) FROM TicketDetail t WHERE t.createdBy.id = :userId GROUP BY t.category")
    List<Object[]> countGroupedByCategoryForUser(@Param("userId") Long userId);

    @Query("SELECT t.priority, COUNT(t) FROM TicketDetail t GROUP BY t.priority")
    List<Object[]> countGroupedByPriority();

    @Query("SELECT t.priority, COUNT(t) FROM TicketDetail t WHERE t.createdBy.id = :userId GROUP BY t.priority")
    List<Object[]> countGroupedByPriorityForUser(@Param("userId") Long userId);

    @Query("SELECT t.createdAt, t.resolvedAt FROM TicketDetail t WHERE t.resolvedAt IS NOT NULL")
    List<Object[]> findResolutionTimestamps();

    @Query("SELECT t.createdAt, t.resolvedAt FROM TicketDetail t WHERE t.resolvedAt IS NOT NULL AND t.createdBy.id = :userId")
    List<Object[]> findResolutionTimestampsForUser(@Param("userId") Long userId);
}
