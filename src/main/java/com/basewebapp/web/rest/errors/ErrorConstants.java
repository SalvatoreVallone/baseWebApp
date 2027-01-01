package com.basewebapp.web.rest.errors;

import java.net.URI;

public final class ErrorConstants {

    public static final String ERR_CONCURRENCY_FAILURE = "error.concurrencyFailure";
    public static final String ERR_DATA_INTEGRITY = "error.dataIntegrity";
    public static final String ERR_VALIDATION = "error.validation";
    public static final String ERR_LAST_ADMIN = "error.lastAdmin";
    public static final String ERR_ROLE_NOT_FOUND = "error.roleNotFound";
    public static final String ERR_ROLE_SYSTEM = "error.roleSystem";
    public static final String ERR_ROLE_NAME_EXISTS = "error.roleNameExists";
    public static final String ERR_ROLE_PARENT_NOT_FOUND = "error.roleParentNotFound";
    public static final String ERR_ROLE_CYCLE = "error.roleCycle";
    public static final String ERR_ROLE_PERMISSION_UNKNOWN = "error.rolePermissionUnknown";
    public static final String ERR_ROLE_PERMISSION_NOT_IN_PARENT = "error.rolePermissionNotInParent";
    public static final String ERR_ROLE_ADMINISTRATOR_NOT_CONFIRMED = "error.roleAdministratorNotConfirmed";
    public static final String ERR_ROLE_CASCADE_NOT_CONFIRMED = "error.roleCascadeNotConfirmed";
    public static final String ERR_ROLE_HAS_CHILDREN = "error.roleHasChildren";
    public static final String ERR_ROLE_ASSIGNED = "error.roleAssigned";
    public static final String ERR_ROLE_NOT_ASSIGNABLE = "error.roleNotAssignable";
    public static final String ERR_ROLES_NOT_TOGETHER = "error.rolesNotTogether";
    public static final String ERR_NOT_FOUND = "error.http.404";
    public static final String ERR_EXTERNAL_LOGIN_EXPIRED = "error.externalLoginExpired";
    public static final String ERR_EXTERNAL_LOGIN_CANCELLED = "error.externalLoginCancelled";
    public static final String ERR_EXTERNAL_LOGIN_FAILED = "error.externalLoginFailed";
    public static final String ERR_EXTERNAL_LOGIN_NOT_ALLOWED = "error.externalLoginNotAllowed";
    public static final String ERR_EXTERNAL_IDENTITY_IN_USE = "error.externalIdentityInUse";
    public static final String ERR_EXTERNAL_IDENTITY_ALREADY_LINKED = "error.externalIdentityAlreadyLinked";
    public static final String ERR_EXTERNAL_IDENTITY_ADMINISTRATOR = "error.externalIdentityAdministrator";
    public static final String PROBLEM_BASE_URL = "https://www.jhipster.tech/problem";
    public static final URI DEFAULT_TYPE = URI.create(PROBLEM_BASE_URL + "/problem-with-message");
    public static final URI CONSTRAINT_VIOLATION_TYPE = URI.create(PROBLEM_BASE_URL + "/constraint-violation");
    public static final URI INVALID_PASSWORD_TYPE = URI.create(PROBLEM_BASE_URL + "/invalid-password");
    public static final URI EMAIL_ALREADY_USED_TYPE = URI.create(PROBLEM_BASE_URL + "/email-already-used");
    public static final URI LOGIN_ALREADY_USED_TYPE = URI.create(PROBLEM_BASE_URL + "/login-already-used");
    public static final URI TOO_MANY_REQUESTS_TYPE = URI.create(PROBLEM_BASE_URL + "/too-many-requests");
    public static final URI LAST_ADMIN_TYPE = URI.create(PROBLEM_BASE_URL + "/last-admin");
    public static final URI ROLE_TYPE = URI.create(PROBLEM_BASE_URL + "/role-rejected");
    public static final URI EXTERNAL_LOGIN_TYPE = URI.create(PROBLEM_BASE_URL + "/external-login");

    private ErrorConstants() {}
}
