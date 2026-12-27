package com.basewebapp.repository;

import com.basewebapp.domain.User;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for the {@link User} entity.
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    String USERS_BY_LOGIN_CACHE = "usersByLogin";

    String USERS_BY_EMAIL_CACHE = "usersByEmail";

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
     * Finds a user with its authorities, from the {@code usersByEmail} cache if present: it can be out of date, so do not use
     * it to authorize. The key of the cache is the email as it is passed here, while the entry removed after a change is the
     * one of the saved email: pass it in lower case.
     *
     * @param email the email, not null.
     * @return the user, empty if it does not exist; a missing user is not cached.
     */
    @Cacheable(cacheNames = USERS_BY_EMAIL_CACHE, unless = "#result == null")
    @EntityGraph(attributePaths = "authorities")
    Optional<User> findOneWithAuthoritiesByEmailIgnoreCase(String email);

    /**
     * Finds a user by email, ignoring the case.
     *
     * @param email the email, not null: null would match every user without an email.
     * @return the user, empty if it does not exist.
     */
    Optional<User> findOneByEmailIgnoreCase(String email);

    /**
     * Finds a user with its authorities, from the {@code usersByLogin} cache if present: it can be out of date, so do not use
     * it to authorize.
     *
     * @param login the login, not null and in lower case as it is saved.
     * @return the user, empty if it does not exist; a missing user is not cached.
     */
    @Cacheable(cacheNames = USERS_BY_LOGIN_CACHE, unless = "#result == null")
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
