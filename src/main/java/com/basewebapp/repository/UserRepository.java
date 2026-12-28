package com.basewebapp.repository;

import com.basewebapp.domain.User;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for the {@link User} entity.
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    /**
     * Finds the user waiting for activation with this key, without locking it: to activate it use
     * {@link UserAccessRepository#lockUserByActivationKey}.
     *
     * @param activationKey the key received by email, not null: null would match every user without a key.
     * @return the user, empty if nobody has the key.
     */
    Optional<User> findOneByActivationKey(String activationKey);

    /**
     * Finds the registrations never confirmed. Users deactivated by an administrator are left out: they have no key.
     *
     * @param dateTime only the users created before this time.
     * @return the users found.
     */
    List<User> findAllByActivatedIsFalseAndActivationKeyIsNotNullAndCreatedDateBefore(Instant dateTime);

    /**
     * Finds the user who asked for a password reset with this key, even if it has expired.
     *
     * @param resetKey the key received by email, not null: null would match every user without a pending reset.
     * @return the user, empty if nobody has the key.
     */
    Optional<User> findOneByResetKey(String resetKey);

    /**
     * Finds a user by email, ignoring the case.
     *
     * @param email the email, not null: null would match every user without an email.
     * @return the user, empty if it does not exist.
     */
    Optional<User> findOneByEmailIgnoreCase(String email);

    /**
     * Finds a user with its authorities, always from the database (B11: no cache, which would show old data after a change
     * made by another instance).
     *
     * @param login the login, not null and in lower case as it is saved.
     * @return the user, empty if it does not exist.
     */
    @EntityGraph(attributePaths = "authorities")
    Optional<User> findOneWithAuthoritiesByLogin(String login);

    /**
     * Finds a user by login.
     *
     * @param login the login, not null and in lower case as it is saved.
     * @return the user, empty if it does not exist.
     */
    Optional<User> findOneByLogin(String login);

    /**
     * Finds the activated users.
     *
     * @param pageable the page and sort to apply.
     * @return the requested page.
     */
    Page<User> findAllByIdNotNullAndActivatedIsTrue(Pageable pageable);
}
