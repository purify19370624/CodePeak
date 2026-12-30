package com.codeleap.problem.version;

/** 判题基础设施暂时不可用，结果不能当作参考解验题失败。 */
public class PublicationValidationUnavailableException extends RuntimeException {
    public PublicationValidationUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
