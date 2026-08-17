package com.harshvardhan.gateway.policy;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface PolicyRuleRepository extends JpaRepository<PolicyRuleEntity, UUID> {

    @Query("""
        select p from PolicyRuleEntity p
        where p.active = true
          and (p.owner is null or p.owner = :owner)
          and (p.model is null or p.model = :model)
        order by p.priority desc
        """)
    List<PolicyRuleEntity> findApplicableRules(@Param("owner") String owner, @Param("model") String model);
}
