package com.financeflow.tracker.category.application;

import com.financeflow.tracker.category.api.CategoryDtos.CategoryRequest;
import com.financeflow.tracker.category.api.CategoryDtos.CategoryResponse;
import com.financeflow.tracker.category.domain.ExpenseCategory;
import com.financeflow.tracker.category.domain.ExpenseCategoryRepository;
import com.financeflow.tracker.common.error.ApiException;
import com.financeflow.tracker.common.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class CategoryService {
    private static final int MAX_CATEGORIES = 100;
    private final ExpenseCategoryRepository categories;

    public CategoryService(ExpenseCategoryRepository categories) {
        this.categories = categories;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> list(boolean activeOnly) {
        UUID userId = CurrentUser.requireId();
        List<ExpenseCategory> result = activeOnly
                ? categories.findAllByUserIdAndActiveTrueOrderBySortOrderAscNameAsc(userId)
                : categories.findAllByUserIdOrderBySortOrderAscNameAsc(userId);
        return result.stream().map(CategoryResponse::from).toList();
    }

    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        UUID userId = CurrentUser.requireId();
        if (categories.countByUserId(userId) >= MAX_CATEGORIES) {
            throw ApiException.unprocessable("CATEGORY_LIMIT_REACHED", "The category limit has been reached.");
        }
        if (categories.existsByUserIdAndNameIgnoreCase(userId, request.name().strip())) {
            throw ApiException.conflict("CATEGORY_NAME_EXISTS", "A category with this name already exists.");
        }
        ExpenseCategory category = ExpenseCategory.create(
                userId, request.name(), request.budgetBucket(), request.color(), request.icon(), request.sortOrder());
        return CategoryResponse.from(categories.save(category));
    }

    @Transactional(readOnly = true)
    public CategoryResponse get(UUID id) {
        return CategoryResponse.from(requireOwned(id, CurrentUser.requireId()));
    }

    @Transactional
    public CategoryResponse update(UUID id, CategoryRequest request) {
        UUID userId = CurrentUser.requireId();
        ExpenseCategory category = requireOwned(id, userId);
        if (!category.getName().equalsIgnoreCase(request.name().strip())
                && categories.existsByUserIdAndNameIgnoreCase(userId, request.name().strip())) {
            throw ApiException.conflict("CATEGORY_NAME_EXISTS", "A category with this name already exists.");
        }
        category.update(request.name(), request.budgetBucket(), request.color(), request.icon(),
                request.sortOrder(), request.active() == null || request.active());
        return CategoryResponse.from(category);
    }

    @Transactional
    public void deactivate(UUID id) {
        ExpenseCategory category = requireOwned(id, CurrentUser.requireId());
        category.deactivate();
    }

    public ExpenseCategory requireOwned(UUID id, UUID userId) {
        return categories.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("CATEGORY_NOT_FOUND", "Category was not found."));
    }
}
