package dev.lncemnlo.ambag.group;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExpenseGroupRepository extends JpaRepository<ExpenseGroup, Long> {

    /** Newest first, with members loaded in the same query. */
    @EntityGraph(attributePaths = "members")
    List<ExpenseGroup> findAllByOrderByCreatedAtDescIdDesc();
}
