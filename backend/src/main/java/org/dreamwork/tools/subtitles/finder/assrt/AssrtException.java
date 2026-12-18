package org.dreamwork.tools.subtitles.finder.assrt;

/**
 * ASSRT API 调用异常。
 */
public class AssrtException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final int status;
    private final int httpStatus;

    public AssrtException(int status, int httpStatus, String message) {
        super(message);
        this.status = status;
        this.httpStatus = httpStatus;
    }

    public AssrtException(int status, String message) {
        this(status, 0, message);
    }

    /**
     * API 响应中的 status 值，网络或解析错误时为 -1。
     */
    public int getStatus() {
        return status;
    }

    /**
     * HTTP 状态码，网络错误时为 0。
     */
    public int getHttpStatus() {
        return httpStatus;
    }
}
