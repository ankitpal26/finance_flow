package com.financeflow.tracker.merchantrule.infrastructure;

import com.financeflow.tracker.merchantrule.domain.MerchantCategoryRule;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MerchantCategoryRuleRepository extends JpaRepository<MerchantCategoryRule, UUID> {
    Optional<MerchantCategoryRule> findByIdAndUserId(UUID id, UUID userId);

    Page<MerchantCategoryRule> findAllByUserId(UUID userId, Pageable pageable);

    List<MerchantCategoryRule> findAllByUserIdAndActiveTrueOrderByPriorityAscCreatedAtAsc(UUID userId);
}
