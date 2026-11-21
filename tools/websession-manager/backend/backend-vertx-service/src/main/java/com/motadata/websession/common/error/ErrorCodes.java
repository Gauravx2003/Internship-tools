package com.motadata.websession.common.error;

public enum ErrorCodes
{

    UNAUTHORIZED,

    FORBIDDEN,

    SESSION_EXPIRED,

    INVALID_REQUEST,

    INVALID_CREDENTIALS,

    USER_ALREADY_EXISTS,

    CREDENTIAL_NOT_FOUND,

    HOST_NOT_FOUND;

    public String getCode()
    {
        return name();
    }
}
