package com.example.demo.Repository;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.enums.Role;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ApplicationUserRepository extends JpaRepository<ApplicationUser, Long> {

    Optional<ApplicationUser> findByUsername(String username);
    @EntityGraph(attributePaths = "customer")
    Optional<ApplicationUser> findByUsernameIgnoreCase(String username);
    @EntityGraph(attributePaths = "customer")
    Optional<ApplicationUser> findByEmailIgnoreCase(String email);
    @EntityGraph(attributePaths = "customer")
    Optional<ApplicationUser> findByCustomerEmailIgnoreCase(String email);

    boolean existsByUsername(String username);

    boolean existsByUsernameIgnoreCase(String username);
    boolean existsByEmailIgnoreCase(String email);

    /** Loads the user together with the linked customer profile. */
    @EntityGraph(attributePaths = "customer")
    Optional<ApplicationUser> findWithCustomerByUsername(String username);

    Optional<ApplicationUser> findByCustomerId(Long customerId);

    boolean existsByCustomerId(Long customerId);

    /** Locks the active accounts of a role until the transaction ends, always in the same order. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from ApplicationUser u where u.role = :role and u.enabled = true order by u.id")
    List<ApplicationUser> lockEnabledByRole(@Param("role") Role role);

    default List<ApplicationUser> lockEnabledAdmins() {
        return lockEnabledByRole(Role.ADMIN);
    }

    /** keyword "" = everybody, filterRole false = all roles. */
    @Query(value = """
            select u from ApplicationUser u
            where (:keyword = '' or lower(u.username) like lower(concat('%', :keyword, '%'))
                                 or lower(u.fullName) like lower(concat('%', :keyword, '%')))
              and (:filterRole = false or u.role = :role)
            """,
            countQuery = """
            select count(u) from ApplicationUser u
            where (:keyword = '' or lower(u.username) like lower(concat('%', :keyword, '%'))
                                 or lower(u.fullName) like lower(concat('%', :keyword, '%')))
              and (:filterRole = false or u.role = :role)
            """)
    Page<ApplicationUser> search(@Param("keyword") String keyword,
                                 @Param("filterRole") boolean filterRole,
                                 @Param("role") Role role,
                                 Pageable pageable);
}