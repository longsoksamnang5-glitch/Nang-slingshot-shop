package com.example.demo.service;

import com.example.demo.dto.ExpenseForm;
import com.example.demo.Entity.Expense;
import com.example.demo.exception.BusinessException;
import com.example.demo.Repository.ExpenseRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
public class ExpenseService {

    public static final List<String> CATEGORIES = List.of(
            "Rent", "Salary", "Shipping", "Packaging", "Marketing",
            "Utilities", "Supplies", "Equipment", "Other");

    private static final LocalDate MIN_DATE = LocalDate.of(2000, 1, 1);
    private static final LocalDate MAX_DATE = LocalDate.of(2100, 12, 31);

    private final ExpenseRepository expenseRepository;
    private final AuditService auditService;

    public ExpenseService(ExpenseRepository expenseRepository, AuditService auditService) {
        this.expenseRepository = expenseRepository;
        this.auditService = auditService;
    }

    /** Search filters with safe defaults, because the queries never accept null. */
    private record Filter(String keyword, String category, LocalDate from, LocalDate to) {
        static Filter of(String keyword, String category, LocalDate from, LocalDate to) {
            String kw = keyword == null ? "" : keyword.trim();
            String cat = (category != null && CATEGORIES.contains(category)) ? category : "";
            LocalDate start = from == null ? MIN_DATE : from;
            LocalDate end = to == null ? MAX_DATE : to;
            if (start.isAfter(end)) {
                LocalDate swap = start;
                start = end;
                end = swap;
            }
            return new Filter(kw, cat, start, end);
        }
    }

    // ------------------------------------------------------------------- read

    @Transactional(readOnly = true)
    public Page<Expense> search(String keyword, String category, LocalDate from, LocalDate to,
                                int page, int size) {
        Filter f = Filter.of(keyword, category, from, to);
        Pageable pageable = PageRequest.of(Math.max(page, 0), size,
                Sort.by(Sort.Order.desc("expenseDate"), Sort.Order.desc("id")));
        return expenseRepository.search(f.keyword(), f.category(), f.from(), f.to(), pageable);
    }

    /** Total of all expenses that match the filters (not only the current page). */
    @Transactional(readOnly = true)
    public BigDecimal total(String keyword, String category, LocalDate from, LocalDate to) {
        Filter f = Filter.of(keyword, category, from, to);
        BigDecimal total = expenseRepository.sumFiltered(f.keyword(), f.category(), f.from(), f.to());
        return total == null ? BigDecimal.ZERO : total;
    }

    @Transactional(readOnly = true)
    public ExpenseForm getForm(Long id) {
        Expense e = find(id);
        ExpenseForm form = new ExpenseForm();
        form.setTitle(e.getTitle());
        form.setCategory(e.getCategory());
        form.setAmount(e.getAmount());
        form.setExpenseDate(e.getExpenseDate());
        form.setNote(e.getNote());
        return form;
    }

    // ------------------------------------------------------------------ write

    @Transactional
    public Expense create(ExpenseForm form, String username) {
        Expense expense = new Expense();
        apply(expense, form);
        expense.setCreatedBy(username);
        expenseRepository.save(expense);
        auditService.log(username, "EXPENSE_CREATED", "Expense", expense.getId(),
                expense.getTitle() + " " + expense.getAmount());
        return expense;
    }

    @Transactional
    public void update(Long id, ExpenseForm form, String username) {
        Expense expense = find(id);
        apply(expense, form);
        expenseRepository.save(expense);
        auditService.log(username, "EXPENSE_UPDATED", "Expense", id,
                expense.getTitle() + " " + expense.getAmount());
    }

    @Transactional
    public void delete(Long id, String username) {
        Expense expense = find(id);
        expenseRepository.delete(expense);
        auditService.log(username, "EXPENSE_DELETED", "Expense", id,
                expense.getTitle() + " " + expense.getAmount());
    }

    // ---------------------------------------------------------------- helpers

    private Expense find(Long id) {
        return expenseRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Expense not found"));
    }

    private static void apply(Expense expense, ExpenseForm form) {
        if (!CATEGORIES.contains(form.getCategory())) {
            throw new BusinessException("Please choose a category from the list");
        }
        expense.setTitle(form.getTitle().trim());
        expense.setCategory(form.getCategory());
        expense.setAmount(form.getAmount());
        expense.setExpenseDate(form.getExpenseDate());
        String note = form.getNote();
        expense.setNote(note == null || note.isBlank() ? null : note.trim());
    }
}