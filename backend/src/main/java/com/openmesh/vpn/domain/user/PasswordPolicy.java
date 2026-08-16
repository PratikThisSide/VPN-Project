package com.openmesh.vpn.domain.user;

import com.openmesh.vpn.domain.common.DomainErrorCode;
import com.openmesh.vpn.domain.common.DomainException;

public record PasswordPolicy(int minLength) {

    public static final PasswordPolicy DEFAULT = new PasswordPolicy(10);

    public void validate(String rawPassword) {
        if (rawPassword == null || rawPassword.length() < minLength) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "Password must be at least " + minLength + " characters");
        }
        if (!rawPassword.chars().anyMatch(Character::isUpperCase)
                || !rawPassword.chars().anyMatch(Character::isLowerCase)
                || !rawPassword.chars().anyMatch(Character::isDigit)) {
            throw new DomainException(DomainErrorCode.VALIDATION_FAILED,
                    "Password must contain upper and lower case letters and a digit");
        }
    }
}