package io.github.xxxyjade.lumirose.common.exception;

/**
 * 框架统一错误码。
 *
 * <p>码段划分：1xxx 配置与参数，2xxx 模型客户端，3xxx Agent，
 * 4xxx 工具，5xxx 仓储，9xxx 内部错误。每个错误码对应一个异常类型，
 * 见 {@link LumiRoseException} 及其子类。
 */
public enum LumiRoseErrorCode {
    // 配置与参数
    CONFIG_INVALID(1001, "invalid configuration"),
    PARAM_INVALID(1002, "invalid argument"),
    // 模型客户端
    CLIENT_HTTP_ERROR(2001, "model request failed"),
    CLIENT_RESPONSE_INVALID(2002, "invalid model response"),
    CLIENT_IO_ERROR(2003, "network request failed"),
    CLIENT_STREAM_INTERRUPTED(2004, "stream interrupted"),
    // Agent
    AGENT_TURN_LIMIT(3001, "turn limit reached"),
    AGENT_OUTPUT_TRUNCATED(3002, "model output truncated"),
    AGENT_RESPONSE_INVALID(3003, "invalid model response"),
    AGENT_CANCELLED(3004, "run cancelled"),
    AGENT_COMPRESSION_FAILED(3005, "context compression failed"),
    // 工具
    TOOL_NOT_FOUND(4001, "tool not registered"),
    TOOL_ARGS_INVALID(4002, "invalid tool arguments"),
    TOOL_EXECUTION_FAILED(4003, "tool execution failed"),
    TOOL_PATH_INVALID(4004, "invalid path"),
    TOOL_FILE_NOT_FOUND(4005, "file not found"),
    TOOL_FILE_EXISTS(4006, "file already exists"),
    TOOL_EDIT_NO_MATCH(4007, "edit target not found"),
    TOOL_EDIT_NOT_UNIQUE(4008, "edit target not unique"),
    // 仓储
    STORAGE_FAILED(5001, "storage operation failed"),
    INTERNAL_ERROR(9001, "internal error");

    private final int code;
    private final String defaultMessage;

    LumiRoseErrorCode(int code, String defaultMessage) {
        this.code = code;
        this.defaultMessage = defaultMessage;
    }

    /**
     * 返回对外错误码。
     *
     * @return 整数错误码
     */
    public int code() {
        return code;
    }

    /**
     * 返回默认中文提示。
     *
     * @return 默认提示文本
     */
    public String defaultMessage() {
        return defaultMessage;
    }
}
