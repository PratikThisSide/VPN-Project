package com.openmesh.vpn.application.ports;

import com.openmesh.vpn.domain.user.Email;
import com.openmesh.vpn.domain.user.Role;
import com.openmesh.vpn.domain.user.UserAccount;
import com.openmesh.vpn.domain.user.UserId;

import java.util.Optional;

public interface UserRepositoryPort {

    Optional<UserAccount> findByEmail(Email email);

    Optional<UserAccount> findById(UserId id);

    UserAccount save(UserAccount user);

    void delete(UserId userId);

    long countActiveUsers();

    void addRole(UserId userId, Role role);
}