package fun.skyandsea.mc.mcstatusapi;

import lombok.Data;
import java.util.List;

/**
 * 服务器状态数据模型
 */
@Data
public class MCServerStatus {
    private boolean online;        // 是否在线
    private String type;           // 服务器类型（Java版）
    private String version;        // 服务器版本
    private Players players;       // 玩家信息
    private String motd;           // 服务器描述（MOTD）
    private String ping;           // 延迟
    private String error;          // 错误信息（离线时）

    /**
     * 玩家信息内部类
     */
    @Data
    public static class Players {
        private int online;        // 在线人数
        private int max;           // 最大人数
        private List<String> list; // 在线玩家列表（可选）
    }
}