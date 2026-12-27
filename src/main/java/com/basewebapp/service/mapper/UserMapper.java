package com.basewebapp.service.mapper;

import com.basewebapp.domain.Authority;
import com.basewebapp.domain.User;
import com.basewebapp.service.dto.AdminUserDTO;
import com.basewebapp.service.dto.UserDTO;
import java.util.*;
import java.util.stream.Collectors;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.springframework.stereotype.Service;

/**
 * Mapper for the entity {@link User} and its DTO called {@link UserDTO}.
 *
 * Normal mappers are generated using MapStruct, this one is hand-coded as MapStruct
 * support is still in beta, and requires a manual step with an IDE.
 */
@Service
public class UserMapper {

    /**
     * Converts users to DTOs with only the public data, skipping the null ones.
     *
     * @param users the users to convert.
     * @return the DTOs, in the same order.
     */
    public List<UserDTO> usersToUserDTOs(List<User> users) {
        return users.stream().filter(Objects::nonNull).map(this::userToUserDTO).toList();
    }

    /**
     * Converts a user to a DTO with only id and login.
     *
     * @param user the user to convert, not null.
     * @return the DTO.
     */
    public UserDTO userToUserDTO(User user) {
        return new UserDTO(user);
    }

    /**
     * Converts users to DTOs with all their data, skipping the null ones.
     *
     * @param users the users to convert, with their authorities loaded.
     * @return the DTOs, in the same order.
     */
    public List<AdminUserDTO> usersToAdminUserDTOs(List<User> users) {
        return users.stream().filter(Objects::nonNull).map(this::userToAdminUserDTO).toList();
    }

    /**
     * Converts a user to a DTO with all its data except password and keys.
     *
     * @param user the user to convert, not null and with its authorities loaded.
     * @return the DTO.
     */
    public AdminUserDTO userToAdminUserDTO(User user) {
        return new AdminUserDTO(user);
    }

    /**
     * Converts DTOs to users, skipping the null ones.
     *
     * @param userDTOs the DTOs to convert.
     * @return the users, in the same order and not attached to the persistence context.
     */
    public List<User> userDTOsToUsers(List<AdminUserDTO> userDTOs) {
        return userDTOs.stream().filter(Objects::nonNull).map(this::userDTOToUser).toList();
    }

    /**
     * Converts a DTO to a user. Password and keys, which the DTO does not have, stay null.
     *
     * @param userDTO the DTO to convert.
     * @return the user, not attached to the persistence context; null if the DTO is null.
     */
    public User userDTOToUser(AdminUserDTO userDTO) {
        if (userDTO == null) {
            return null;
        } else {
            User user = new User();
            user.setId(userDTO.getId());
            user.setLogin(userDTO.getLogin());
            user.setFirstName(userDTO.getFirstName());
            user.setLastName(userDTO.getLastName());
            user.setEmail(userDTO.getEmail());
            user.setImageUrl(userDTO.getImageUrl());
            user.setCreatedBy(userDTO.getCreatedBy());
            user.setCreatedDate(userDTO.getCreatedDate());
            user.setLastModifiedBy(userDTO.getLastModifiedBy());
            user.setLastModifiedDate(userDTO.getLastModifiedDate());
            user.setActivated(userDTO.isActivated());
            user.setLangKey(userDTO.getLangKey());
            Set<Authority> authorities = this.authoritiesFromStrings(userDTO.getAuthorities());
            user.setAuthorities(authorities);
            return user;
        }
    }

    /**
     * Builds the authorities from their names, without checking that they exist.
     *
     * @param authoritiesAsString the names, null for none.
     * @return the authorities, never null.
     */
    private Set<Authority> authoritiesFromStrings(Set<String> authoritiesAsString) {
        Set<Authority> authorities = new HashSet<>();

        if (authoritiesAsString != null) {
            authorities = authoritiesAsString
                .stream()
                .map(string -> {
                    Authority auth = new Authority();
                    auth.setName(string);
                    return auth;
                })
                .collect(Collectors.toSet());
        }

        return authorities;
    }

    /**
     * Builds a user with only the id, to refer to an existing one without reading it.
     *
     * @param id the id of the user.
     * @return the user, null if the id is null.
     */
    public User userFromId(Long id) {
        if (id == null) {
            return null;
        }
        User user = new User();
        user.setId(id);
        return user;
    }

    /**
     * Converts a related user to a DTO with only the id. MapStruct uses it with the name {@code id}.
     *
     * @param user the related user.
     * @return the reduced DTO, null if the user is null.
     */
    @Named("id")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    public UserDTO toDtoId(User user) {
        if (user == null) {
            return null;
        }
        UserDTO userDto = new UserDTO();
        userDto.setId(user.getId());
        return userDto;
    }

    /**
     * Converts related users to DTOs with only the id. MapStruct uses it with the name {@code idSet}.
     *
     * @param users the related users.
     * @return the reduced DTOs, empty if the set is null.
     */
    @Named("idSet")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    public Set<UserDTO> toDtoIdSet(Set<User> users) {
        if (users == null) {
            return Set.of();
        }

        Set<UserDTO> userSet = new HashSet<>();
        for (User userEntity : users) {
            userSet.add(this.toDtoId(userEntity));
        }

        return userSet;
    }

    /**
     * Converts a related user to a DTO with only id and login. MapStruct uses it with the name {@code login}.
     *
     * @param user the related user.
     * @return the reduced DTO, null if the user is null.
     */
    @Named("login")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    @Mapping(target = "login", source = "login")
    public UserDTO toDtoLogin(User user) {
        if (user == null) {
            return null;
        }
        UserDTO userDto = new UserDTO();
        userDto.setId(user.getId());
        userDto.setLogin(user.getLogin());
        return userDto;
    }

    /**
     * Converts related users to DTOs with only id and login. MapStruct uses it with the name {@code loginSet}.
     *
     * @param users the related users.
     * @return the reduced DTOs, empty if the set is null.
     */
    @Named("loginSet")
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "id")
    @Mapping(target = "login", source = "login")
    public Set<UserDTO> toDtoLoginSet(Set<User> users) {
        if (users == null) {
            return Set.of();
        }

        Set<UserDTO> userSet = new HashSet<>();
        for (User userEntity : users) {
            userSet.add(this.toDtoLogin(userEntity));
        }

        return userSet;
    }
}
