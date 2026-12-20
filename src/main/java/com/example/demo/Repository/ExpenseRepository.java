package com.example.demo.Repository;

import com.example.demo.dto.ExpenseRow;
import com.example.demo.Entity.Expense;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    @Query("select sum(e.amount) from Expense e")
    BigDecimal sumAllExpenses();

    @Query("""
            select new com.example.demo.dto.ExpenseRow(e.expenseDate, e.category, e.amount)
            from Expense e
            where e.expenseDate >= :fromDate and e.expenseDate <= :toDate
            """)
    List<ExpenseRow> findRows(@Param("fromDate") LocalDate fromDate, @Param("toDate") LocalDate toDate);

    List<Expense> findByExpenseDateOrderByIdAsc(LocalDate expenseDate);

    /** No parameter is ever null: keyword "" = no keyword filter, category "" = all categories. */
    @Query(value = """
            select e from Expense e
            where (:keyword = '' or lower(e.title) like lower(concat('%', :keyword, '%')))
              and (:category = '' or e.category = :category)
              and e.expenseDate >= :fromDate and e.expenseDate <= :toDate
            """,
            countQuery = """
            select count(e) from Expense e
            where (:keyword = '' or lower(e.title) like lower(concat('%', :keyword, '%')))
              and (:category = '' or e.category = :category)
              and e.expenseDate >= :fromDate and e.expenseDate <= :toDate
            """)
    Page<Expense> search(@Param("keyword") String keyword,
                         @Param("category") String category,
                         @Param("fromDate") LocalDate fromDate,
                         @Param("toDate") LocalDate toDate,
                         Pageable pageable);

    @Query("""
            select sum(e.amount) from Expense e
            where (:keyword = '' or lower(e.title) like lower(concat('%', :keyword, '%')))
              and (:category = '' or e.category = :category)
              and e.expenseDate >= :fromDate and e.expenseDate <= :toDate
            """)
    BigDecimal sumFiltered(@Param("keyword") String keyword,
                           @Param("category") String category,
                           @Param("fromDate") LocalDate fromDate,
                           @Param("toDate") LocalDate toDate);
}