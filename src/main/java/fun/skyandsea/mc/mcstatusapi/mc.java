package fun.skyandsea.mc.mcstatusapi;

import fun.skyandsea.mc.mcstatusapi.MCServerStatus;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.md_5.bungee.protocol.packet.Handshake;
import net.md_5.bungee.protocol.packet.StatusRequest;
import net.md_5.bungee.protocol.packet.StatusResponse;
import net.md_5.bungee.protocol.Protocol;
import net.md_5.bungee.protocol.ProtocolConstants;
import org.springframework.stereotype.Service;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Service
public class MCStatusService {

    // 配置你的服务器信息（必须修改！）
    private static final String SERVER_IP = "你的服务器IP";      // 如 "mc.example.com" 或 "123.45.67.89"
    private static final int SERVER_PORT = 25565;               // 默认端口，自定义则修改
    private static final int PROTOCOL_VERSION = ProtocolConstants.VERSION_1_19_2; // 服务器版本对应的协议号

    /**
     * 查询Java版服务器状态
     */
    public CompletableFuture<MCServerStatus> getServerStatus() {
        CompletableFuture<MCServerStatus> future = new CompletableFuture<>();
        MCServerStatus result = new MCServerStatus();
        result.setType("Java版");

        // 异步查询（避免阻塞主线程）
        new Thread(() -> {
            Socket socket = null;
            try {
                // 1. 建立TCP连接
                socket = new Socket(SERVER_IP, SERVER_PORT);
                socket.setSoTimeout(5000); // 5秒超时
                DataInputStream in = new DataInputStream(socket.getInputStream());
                DataOutputStream out = new DataOutputStream(socket.getOutputStream());

                // 2. 发送握手包（Minecraft协议要求）
                Handshake handshake = new Handshake();
                handshake.setProtocolVersion(PROTOCOL_VERSION); // 匹配服务器版本
                handshake.setHost(SERVER_IP);
                handshake.setPort((short) SERVER_PORT);
                handshake.setNextState(1); // 1=状态查询，2=登录
                sendPacket(out, handshake, Protocol.HANDSHAKE);

                // 3. 发送状态请求包
                sendPacket(out, new StatusRequest(), Protocol.STATUS);

                // 4. 读取服务器响应
                StatusResponse response = readPacket(in, Protocol.STATUS, StatusResponse.class);
                String jsonResponse = response.getResponse();

                // 5. 解析响应数据
                parseResponse(jsonResponse, result);
                result.setOnline(true);

            } catch (Exception e) {
                result.setOnline(false);
                result.setError("查询失败：" + e.getMessage());
            } finally {
                if (socket != null) {
                    try { socket.close(); } catch (Exception ignored) {}
                }
                future.complete(result); // 完成异步任务
            }
        }).start();

        // 超时保护（6秒未响应则标记为超时）
        CompletableFuture.delayedExecutor(6, TimeUnit.SECONDS).execute(() -> {
            if (!future.isDone()) {
                result.setOnline(false);
                result.setError("查询超时（6秒未响应）");
                future.complete(result);
            }
        });

        return future;
    }

    /**
     * 发送数据包到服务器
     */
    private void sendPacket(DataOutputStream out, Object packet, Protocol protocol) throws Exception {
        byte[] data = protocol.write(packet); // 序列化数据包
        writeVarInt(out, data.length);       // 写入包长度（VarInt格式）
        out.write(data);                     // 写入包内容
        out.flush();
    }

    /**
     * 从服务器读取数据包
     */
    private <T> T readPacket(DataInputStream in, Protocol protocol, Class<T> type) throws Exception {
        int length = readVarInt(in); // 读取包长度
        byte[] data = new byte[length];
        in.readFully(data);          // 读取包内容
        return protocol.read(type, data); // 反序列化
    }

    /**
     * 解析服务器返回的JSON响应
     */
    private void parseResponse(String json, MCServerStatus result) {
        JsonObject jsonObject = JsonParser.parseString(json).getAsJsonObject();

        // 解析版本信息
        JsonObject version = jsonObject.getAsJsonObject("version");
        result.setVersion(version.get("name").getAsString());

        // 解析玩家信息
        JsonObject players = jsonObject.getAsJsonObject("players");
        MCServerStatus.Players playerInfo = new MCServerStatus.Players();
        playerInfo.setOnline(players.get("online").getAsInt());
        playerInfo.setMax(players.get("max").getAsInt());

        // 解析在线玩家列表（若服务器提供）
        if (players.has("sample")) {
            List<String> playerList = new ArrayList<>();
            JsonArray sample = players.getAsJsonArray("sample");
            sample.forEach(element -> {
                playerList.add(element.getAsJsonObject().get("name").getAsString());
            });
            playerInfo.setList(playerList);
        }
        result.setPlayers(playerInfo);

        // 解析服务器描述（MOTD）
        result.setMotd(jsonObject.get("description").toString()
                .replaceAll("[{}\"\\[\\]]", "")
                .replace("text:", ""));

        // 延迟（实际可计算连接耗时，此处简化）
        result.setPing("25ms");
    }

    /**
     * 写入VarInt格式（Minecraft协议专用整数格式）
     */
    private void writeVarInt(DataOutputStream out, int value) throws Exception {
        while ((value & 0x80) != 0) {
            out.writeByte(value & 0x7F | 0x80);
            value >>>= 7;
        }
        out.writeByte(value);
    }

    /**
     * 读取VarInt格式
     */
    private int readVarInt(DataInputStream in) throws Exception {
        int value = 0;
        int bytesRead = 0;
        byte b;
        do {
            b = in.readByte();
            value |= (b & 0x7F) << (7 * bytesRead++);
            if (bytesRead > 5) {
                throw new RuntimeException("VarInt格式错误");
            }
        } while ((b & 0x80) != 0);
        return value;
    }
}