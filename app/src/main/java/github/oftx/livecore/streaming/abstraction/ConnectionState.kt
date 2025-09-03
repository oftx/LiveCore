package github.oftx.livecore.streaming.abstraction

/**
 * 定义所有可能的连接状态，用于驱动 UI 显示
 */
enum class ConnectionState {
    IDLE,       // 空闲
    CONNECTING, // 连接中
    CONNECTED,  // 已连接 (正在推流)
    FAILED,     // 连接失败
    DISCONNECTED// 已断开
}