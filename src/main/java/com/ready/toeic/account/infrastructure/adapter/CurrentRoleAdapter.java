package com.ready.toeic.account.infrastructure.adapter;

import com.ready.toeic.account.domain.entity.AccountRepository;
import com.ready.toeic.global.security.CurrentRole;
import com.ready.toeic.global.security.Role;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class CurrentRoleAdapter implements CurrentRole {

    private final AccountRepository accounts;

    CurrentRoleAdapter(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public Optional<Role> find(long accountId) {
        return accounts.findRole(accountId);
    }
}
