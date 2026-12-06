package com.carrental.common;

public interface ErrorCode {

    int OK = 0;
    int UNAUTHORIZED = 401;
    int FORBIDDEN = 403;
    int BAD_REQUEST = 4001;
    int TOO_MANY_REQUESTS = 429;
    int BIZ_ERROR = 5001;
    int AI_ERROR = 5002;
}
