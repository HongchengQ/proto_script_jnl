package cn.hongchengq.proto_script_jnl;

import lombok.ToString;
import lombok.extern.slf4j.Slf4j;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
public class Split {
    // 存储路径
    static String outputProtoDirectory = Config.getConfig().splitOutputDirectory;

    // 顶层 message
    static List<TopFloorMessagesData> topFloorMessages = new ArrayList<>();
    // 顶层 message 输出黑名单 - 这里面的 messageName 都不会输出
    static List<String> topMessageBlackList;

    // 存储所有文件头部基本信息 - syntax、package、import等 (是根据大proto复制来的)
    static List<String> headerLines = new ArrayList<>();

    /**
     * 入口方法
     *
     * @param replaceFilePath Replace后传入的路径
     */
    public static void start(String replaceFilePath) {
        if (replaceFilePath == null) {
            log.error("由于传入路径为空 不继续对文件分割");
            return;
        }

        try {
            // 确保输出目录存在
            Files.createDirectories(Paths.get(outputProtoDirectory));

            if (Config.getConfig().clearOutputFolderForever) {
                // 删除输出目录下的所有内容
                Tools.deleteDirectoryContents((Paths.get(outputProtoDirectory)));
            }

            Files.createDirectories(Paths.get(outputProtoDirectory + File.separator + "v1" ));
            Files.createDirectories(Paths.get(outputProtoDirectory + File.separator + "v2" ));

            headerLines.add("// Game Version: " + Config.getConfig().gameVersion + "\n");

            // 解析 proto 文件的每一行
            parseProtoFileLines(replaceFilePath);

            // 自定义文件头部内容添加进 headerLines
            headerLines.addAll(Arrays.asList(Config.getConfig().headerContent));

            // 记录全局需要 import 的 name
            List<String> allImportMessages = topFloorMessages.parallelStream()
                    .flatMap(metadata -> metadata.needImportMessage.stream())
                    .distinct()
                    .toList();

            // proto 输出黑名单
            topMessageBlackList = parseMessageBlackListFileLines();

            // 遍历每个顶层 message 进行数据清理和创建 proto
            for (TopFloorMessagesData topFloorMessage : topFloorMessages) {

                // 检测是否在黑名单
                if (topMessageBlackList.contains(topFloorMessage.name) ||
                        topMessageBlackList.contains(String.valueOf(topFloorMessage.cmdId))
                ) continue;

                // 清除被嵌套进message的message
                for (String name : topFloorMessage.extraNestedMessagesName) {
                    topFloorMessage.needImportMessage.remove(name);
                }

                // needImportMessage 去重
                List<String> importMessage = topFloorMessage.needImportMessage;
                topFloorMessage.needImportMessage = new ArrayList<>(new LinkedHashSet<>(importMessage));

                // name含Bin的为数据结构，不需要跳过
                if (!topFloorMessage.name.contains("Bin")) {
                    // 有cmdId 并且名称是全大写未解混淆的proto
                    if (topFloorMessage.cmdId != 0 && topFloorMessage.name.matches("[A-Z]+"))
                        continue;
                    // 无cmdId 并且不在全局需要import的记录中
                    if (topFloorMessage.cmdId == 0 && !allImportMessages.contains(topFloorMessage.name))
                        continue;
                }

                // 创建 proto 文件
                createProtoFileV1(topFloorMessage);
                createProtoFileV2(topFloorMessage);
            }
            log.info("Proto文件分割完成，共生成 {} 个文件，输出目录: {}", topFloorMessages.size(), outputProtoDirectory);

            // 创建 PacketOpcodes.java
            if (Config.getConfig().getPacketOpcodesOptional().isCreatePacketOpcodes()) {
                Path OpFileDirectory = Paths.get(Config.getConfig().getPacketOpcodesOptional().getOpsOutputDirectory());
                Path OpFilePath = Paths.get(OpFileDirectory + "/PacketOpcodes.java");

                // 确保输出目录存在
                Files.createDirectories(OpFileDirectory);

                if (Config.getConfig().clearOutputFolderForever) {
                    // 删除输出目录下的所有内容
                    Tools.deleteDirectoryContents(OpFileDirectory);
                }

                try (BufferedWriter OpWriter = Files.newBufferedWriter(OpFilePath)) {
                    OpWriter.write(Config.getConfig().getPacketOpcodesOptional().getPacketHeader() + "\n");
                    OpWriter.newLine();
                    OpWriter.write("public final class PacketOpcodes {\n");
                    for (TopFloorMessagesData message : topFloorMessages) {
                        if (message.cmdId == 0) {
                            continue;
                        }
                        OpWriter.write("    public static final int " + message.name + " = " + message.cmdId + ";\n");
                    }
                    OpWriter.write("}\n");
                }
                log.info("{} 已生成完毕", OpFilePath);
            }

            // create XorFieldConfig
            if (Config.getConfig().getGenerateXorFieldConfig().isEnableGenerateXorFieldConfig()) {
                Path fileDir = Paths.get(Config.getConfig().getGenerateXorFieldConfig().getXorOutputDirectory());
                Path FilePath = Paths.get(fileDir + "/XorFieldConfig.tsv");

                // 确保输出目录存在
                Files.createDirectories(fileDir);

                if (Config.getConfig().clearOutputFolderForever) {
                    // 删除输出目录下的所有内容
                    Tools.deleteDirectoryContents(fileDir);
                }

                try (BufferedWriter Writer = Files.newBufferedWriter(FilePath)) {
                    Writer.write("CmdId\tMessageName\tFiledId\tMagicNumber1\tMagicNumber2\tMagicNumberOperatorMode");
                    Writer.newLine();
                    for (TopFloorMessagesData message : topFloorMessages) {
                        if (message.filedMagicNumberMap == null || message.filedMagicNumberMap.isEmpty()) {
                            continue;
                        }
                        for (TopFloorMessagesData.FiledMagicNumberMap map : message.filedMagicNumberMap) {
                            Writer.write(message.cmdId + "\t" + message.name + "\t" + map.filedId + "\t" +
                                    map.magicNumber1 + "\t" + map.magicNumber2 + "\t" + map.mode);
                            Writer.newLine();
                        }
                    }
                }
                log.info("{} 已生成完毕", FilePath);
            }
        } catch (IOException e) {
            log.error(String.valueOf(e));
        }
    }

    /**
     * 解析 message 输出黑名单文件的每一行
     *
     * @return 需要黑名单的 list (name/cmdId)
     */
    public static List<String> parseMessageBlackListFileLines() {
        Config.ConfigBean.GenerateMessageBlacklistOptional configOptional = Config.getConfig()
                .getGenerateMessageBlacklistOptional();

        if (!configOptional.isEnableBlacklist()) return Collections.singletonList("null");

        return Tools.getJsonTrueKeys(configOptional.getBlacklistFilePath());
    }

    /**
     * 解析 proto 文件的每一行
     */
    public static void parseProtoFileLines(String inputProtoFilePath) throws IOException {
        List<String> lines = Files.readAllLines(Paths.get(inputProtoFilePath));

        // message嵌套深度: 当行内出现可以嵌套或被嵌套的类型时 +1, 匹配到 "}" 符号时 -1, 归零时生成一个新的message
        int messageNestingAllowance = 0;
        // 最后一次读取的 cmdId
        int lastCmdId = 0;

        for (String line : lines) {
            boolean isNestingTypeLine = false;  // 是可以嵌套类型行
            String lineImportMessage = null;      // 行导入自定义类型

            // 移除每行前导和尾随空格
            String trimmedLine = line.trim();

            // 收集文件头部信息
            if (topFloorMessages.isEmpty() &&
                    (trimmedLine.startsWith("syntax") ||
                            trimmedLine.startsWith("package") ||
                            trimmedLine.startsWith("import"))) {
                headerLines.add(line);
                continue;
            }

            if (trimmedLine.startsWith(ConstProtoType.getDumpedCmdId() + " ")) {
                Integer CmdId = extractCmdId(trimmedLine); // 提取 CmdId
                lastCmdId = Objects.requireNonNullElse(CmdId, 0);
            } else if (trimmedLine.startsWith(ConstProtoType.getDumpedCmdId2() + " ") ||
                    trimmedLine.startsWith(ConstProtoType.getDumpedCmdId()) ||
                    trimmedLine.startsWith(ConstProtoType.getDumpedCmdId2())
            ) {
                log.warn("不正确的CmdId注释:{}，请注意大小写与空格；正确格式:{}", trimmedLine, ConstProtoType.getDumpedCmdId() + " 666");
            }

            // 构建 messages
            for (String NestingType : ConstProtoType.getConstNestingType()) {
                // 行内出现可以嵌套或被嵌套的类型
                if (trimmedLine.startsWith(NestingType + " ")) {
                    String messageName = extractTypeName(trimmedLine, NestingType); // 提取message名称
                    if (messageName != null) {
                        // 没有message嵌套余量时 代表已经进入下一个message了
                        if (messageNestingAllowance == 0) {
                            // 这时可以构建 newMessage
                            TopFloorMessagesData newMessage = new TopFloorMessagesData();
                            newMessage.name = messageName;
                            newMessage.cmdId = lastCmdId;
                            // 向 messages 添加 newMessage
                            topFloorMessages.add(newMessage);

                            lastCmdId = 0;
                        } else {
                            // 当前message在上一层嵌套中 需要导入
                            topFloorMessages.getLast().extraNestedMessagesName.add(messageName);
                        }
                        messageNestingAllowance++;
                    }
                    isNestingTypeLine = true;
                    break;
                }
            }

            // 分析xor字段
            TopFloorMessagesData.FiledMagicNumberMap xorMap = extractFiledMagicNumber(line);
            if (xorMap != null && topFloorMessages != null && !topFloorMessages.isEmpty()) {
                topFloorMessages.getLast().filedMagicNumberMap.add(xorMap);
            }

            int fieldTypeMaxCount = ConstProtoType.getSimpleType().size();
            int fieldTypeCount = 0; // 已经查找过的固定类型, 等于max时代表这一行不是固定类型 极大可能是自定义类型 需要移交下一步操作, 等于0时后续也不需要操作

            // 查找需要导入的自定义类型
            for (String fieldType : ConstProtoType.getSimpleType()) {
                if (isNestingTypeLine) break;

                // 如果行开头是基本数据类型 直接退出循环
                if (trimmedLine.startsWith(fieldType + " ")) {
                    fieldTypeCount = 0;
                    break;
                }

                fieldTypeCount++;
            }

            if ((fieldTypeCount == fieldTypeMaxCount)) {
                // 提取字段类型名称
                lineImportMessage = extractFieldType(trimmedLine);
            }

            // 根据符号判断已经进入方法末尾
            if (trimmedLine.equals("}")) {
                messageNestingAllowance--;
            }

            // messages已录入，并且录入不是cmdId那一行
            if (!topFloorMessages.isEmpty() && !trimmedLine.startsWith(ConstProtoType.getDumpedCmdId() + " ")) {
                // 向顶层message加入自身行
                topFloorMessages.getLast().lines.add(line);
                // 向顶层message加入需要import的message
                if (lineImportMessage != null && !isNestingTypeLine) {
                    topFloorMessages.getLast().needImportMessage.add(lineImportMessage);
                }
            }

        }
    }

    /**
     * 提取类型后面的名称
     *
     * @param line 行
     * @param type 前往下面的方法查看 cn.hongchengq.ConstProtoType#getNestingType()
     * @return 类型后面的名称 如: GetPlayerTokenReq/Retcode
     */
    private static String extractTypeName(String line, String type) {
        Pattern pattern = Pattern.compile(type + "\\s+([\\w_]+)");
        Matcher matcher = pattern.matcher(line.trim());
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    /**
     * 提取需要导入的自定义类型
     *
     * @param line 行
     * @return 需要导入的自定义类型
     */
    private static String extractFieldType(String line) {
        String customType = null;

        // 对于简单行(类型) 使用这样的方式
        Pattern pattern = Pattern.compile("^\\s*([\\w_]+)");
        Matcher matcher = pattern.matcher(line);
        if (matcher.find()) {
            customType = matcher.group(1);
        }
        if (customType == null) return null;

        // 跳过enum值定义行（如 ada = 0; 这样的行）
        Pattern enumValuePattern = Pattern.compile("^\\s*[\\w_]+\\s*=\\s*\\d+\\s*;");
        Matcher enumValueMatcher = enumValuePattern.matcher(line.trim());
        if (enumValueMatcher.find()) {
            return null; // 这是enum值定义行，不需要导入任何类型
        }

        if (customType.equals(ConstProtoType.getRepeatedType())) {
            // 处理 repeated 类型
            Pattern repeatedPattern = Pattern.compile("repeated\\s+([\\w_]+)");
            Matcher repeatedMatcher = repeatedPattern.matcher(line);
            if (repeatedMatcher.find()) {
                String repeatedType = repeatedMatcher.group(1);
                // 检查是否为自定义类型（非基本类型）
                if (!ConstProtoType.getSimpleType().contains(repeatedType)) {
                    customType = repeatedType;
                }
            }
        } else if (customType.equals(ConstProtoType.getMapType())) {
            // 处理 map 类型
            Pattern mapPattern = Pattern.compile("map<\\s*([\\w_]+)\\s*,\\s*([\\w_]+)\\s*>");
            Matcher mapMatcher = mapPattern.matcher(line);
            if (mapMatcher.find()) {
                String mapValueType = mapMatcher.group(2); // 只关心值类型，键类型通常是基本类型
                // 检查值类型是否为自定义类型（非基本类型）
                if (!ConstProtoType.getSimpleType().contains(mapValueType)) {
                    customType = mapValueType;
                }
            }
        } else if (customType.equals(ConstProtoType.getOptionalType())) {
            // 处理 optional 类型
            Pattern optionalPattern = Pattern.compile("optional\\s+([\\w_]+)");
            Matcher optionalMatcher = optionalPattern.matcher(line);
            if (optionalMatcher.find()) {
                String optionalType = optionalMatcher.group(1);
                // 检查是否为自定义类型（非基本类型）
                if (!ConstProtoType.getSimpleType().contains(optionalType)) {
                    customType = optionalType;
                }
            }
        } else if (customType.contains(".")) {
            return null;
        }

        // 检查是否为基本类型，如果是则不返回
        if (ConstProtoType.getAllConstTypes().contains(customType)) {
            return null;
        }

        return customType;
    }

    /**
     * 提取 CmdId 后面的数字
     * 目标行示例: // CmdId: 46
     *
     * @param line 行
     * @return CmdId
     */
    private static Integer extractCmdId(String line) {
        Pattern pattern = Pattern.compile("//\\s+CmdId:\\s+(\\d+)");
        Matcher matcher = pattern.matcher(line.trim());
        if (matcher.find()) {
            try {
                return Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    enum MagicNumberOperatorMode {
        none,
        xorAndAdder,        // 先xor再加
        xorAndSubtract,     // 先xor再减
        adderAndXor,        // 先加再xor
        subtractAndXor      // 先减再xor
    }

    /**
     * 提取 CUSTOM_ENCRYPT 后面的两个魔数 以及 filedId
     */
    private static TopFloorMessagesData.FiledMagicNumberMap extractFiledMagicNumber(String line) {
        TopFloorMessagesData.FiledMagicNumberMap map = new TopFloorMessagesData.FiledMagicNumberMap();

        // 匹配模式，处理 ^ + - 符号的任意顺序组合
        Pattern pattern = Pattern.compile(
                "=\\s*(\\d+)\\s*;.*CUSTOM_ENCRYPT:\\s*\\(VALUE\\s*([+\\-^])\\s*(0[Xx][0-9A-Fa-f]+|\\d+)\\)\\s*([+\\-^/])\\s*(0[Xx][0-9A-Fa-f]+|\\d+)"
        );

        Matcher matcher = pattern.matcher(line.trim());

        if (matcher.find()) {
            try {
                // 提取字段ID
                int fieldId = Integer.parseInt(matcher.group(1));

                // 提取操作符和操作数
                String operator1 = matcher.group(2);  // 第一个操作符 (^, +, -)
                String operand1 = matcher.group(3);   // 第一个操作数 (可能是0X格式或数字)
                String operator2 = matcher.group(4);  // 第二个操作符 (^, +, -)
                String operand2 = matcher.group(5);   // 第二个操作数 (可能是0X格式或数字)

                if (fieldId == 0 || operator1 == null || operand1 == null ||
                        operator2 == null || operand2 == null
                ) {
                    log.error("提取xor字段魔数时发生错误，关键字段为0或null");
                    return null;
                }

                map.filedId = fieldId;
                map.magicNumber1 = operand1.toUpperCase();
                map.magicNumber2 = operand2.toUpperCase();

                // 根据运算符确定模式
                if (operator1.equals("^") && operator2.equals("+")) {
                    map.mode = MagicNumberOperatorMode.xorAndAdder;
                } else if (operator1.equals("^") && operator2.equals("-")) {
                    map.mode = MagicNumberOperatorMode.xorAndSubtract;
                } else if (operator1.equals("+") && operator2.equals("^")) {
                    map.mode = MagicNumberOperatorMode.adderAndXor;
                } else if (operator1.equals("-") && operator2.equals("^")) {
                    map.mode = MagicNumberOperatorMode.subtractAndXor;
                } else {
                    // 未知模式
                    log.error("提取xor字段魔数时发生错误，未知模式");
                    map.mode = MagicNumberOperatorMode.none;
                }

            } catch (NumberFormatException e) {
                log.error("提取xor字段魔数时发生错误，未知错误");
                // 解析数字失败时返回空Map
                return null;
            }
        } else {
            return null;
        }

        return map;
    }

    /**
     * 递归收集所有依赖的message定义
     *
     * @param messageName 当前message名称
     * @param visited     已访问的消息集合（防止循环依赖）
     * @return 所有依赖的message定义行列表
     */
    private static List<String> collectDependencies(String messageName, Set<String> visited) {
        List<String> dependencies = new ArrayList<>();

        // 防止循环依赖
        if (visited.contains(messageName)) {
            return dependencies;
        }
        visited.add(messageName);

        // 查找对应的TopFloorMessagesData
        TopFloorMessagesData currentMessage = topFloorMessages.stream()
                .filter(msg -> msg.name.equals(messageName))
                .findFirst()
                .orElse(null);

        if (currentMessage == null) {
            log.warn("找不到message: {}", messageName);
            return dependencies;
        }

        // 递归收集所有依赖
        for (String dependencyName : currentMessage.needImportMessage) {
            // 跳过自身
            if (dependencyName.equals(messageName)) {
                continue;
            }

            // 递归收集依赖的依赖
            List<String> nestedDependencies = collectDependencies(dependencyName, visited);
            dependencies.addAll(nestedDependencies);
        }

        // 添加当前message的定义
        dependencies.addAll(currentMessage.lines);

        return dependencies;
    }

    /**
     * 对依赖列表进行拓扑排序，解决循环依赖问题
     *
     * @param messageNames 需要排序的消息名称列表
     * @return 排序后的消息名称列表
     */
    private static List<String> topologicalSort(List<String> messageNames) {
        // 构建依赖图
        Map<String, Set<String>> graph = new HashMap<>();
        Map<String, Integer> inDegree = new HashMap<>();

        // 初始化
        for (String name : messageNames) {
            graph.put(name, new HashSet<>());
            inDegree.put(name, 0);
        }

        // 构建依赖关系
        for (String name : messageNames) {
            TopFloorMessagesData msg = topFloorMessages.stream()
                    .filter(m -> m.name.equals(name))
                    .findFirst()
                    .orElse(null);

            if (msg != null) {
                for (String dep : msg.needImportMessage) {
                    if (messageNames.contains(dep) && !dep.equals(name)) {
                        graph.get(dep).add(name); // dep -> name
                        inDegree.put(name, inDegree.get(name) + 1);
                    }
                }
            }
        }

        // 拓扑排序
        Queue<String> queue = new LinkedList<>();
        List<String> result = new ArrayList<>();

        // 将入度为0的节点加入队列
        for (Map.Entry<String, Integer> entry : inDegree.entrySet()) {
            if (entry.getValue() == 0) {
                queue.offer(entry.getKey());
            }
        }

        while (!queue.isEmpty()) {
            String current = queue.poll();
            result.add(current);

            // 更新相邻节点的入度
            for (String neighbor : graph.get(current)) {
                inDegree.put(neighbor, inDegree.get(neighbor) - 1);
                if (inDegree.get(neighbor) == 0) {
                    queue.offer(neighbor);
                }
            }
        }

        // 检查是否存在循环依赖
        if (result.size() != messageNames.size()) {
            log.debug("检测到循环依赖，将按原有顺序处理,messageNames:{}", messageNames);
            return messageNames;
        }

        return result;
    }

    private static void createProtoFileV2(TopFloorMessagesData proto) {
        // 抽样检测
        if (proto.name.equals("UpdateAbilityCreatedMovingPlatformNotify")) {
            log.info("抽样检测:\n{}", proto);
        }

        String fileName = outputProtoDirectory + File.separator + "v2" + File.separator + proto.name + ".proto";

        try (BufferedWriter writer = Files.newBufferedWriter(Paths.get(fileName))) {
            writer.write("// " + Main.PROJECT_ADDRESS + "\n");
            writer.write("// usedTime: " + Main.usedTime + "\n");
            writer.newLine();

            // 写入头部信息
            for (String headerLine : headerLines) {
                writer.write(headerLine);
                writer.newLine();
            }
            // 添加空行分隔
            writer.newLine();

            // 收集所有需要的依赖message名称
            Set<String> allDependencies = new HashSet<>(proto.needImportMessage);

            // 递归收集所有间接依赖
            Set<String> visited = new HashSet<>();
            visited.add(proto.name); // 防止包含自身

            for (String dependencyName : new ArrayList<>(allDependencies)) {
                List<String> nestedDeps = collectDependencies(dependencyName, visited);
                // 从nestedDeps中提取message名称
                for (String line : nestedDeps) {
                    String trimmedLine = line.trim();
                    for (String nestingType : ConstProtoType.getConstNestingType()) {
                        if (trimmedLine.startsWith(nestingType + " ")) {
                            String depName = extractTypeName(trimmedLine, nestingType);
                            if (depName != null && !depName.equals(proto.name)) {
                                allDependencies.add(depName);
                            }
                        }
                    }
                }
            }

            // 对依赖进行拓扑排序
            List<String> sortedDependencies = topologicalSort(new ArrayList<>(allDependencies));

            // 写入依赖的message定义
            Set<String> writtenMessages = new HashSet<>();
            for (String dependencyName : sortedDependencies) {
                // 跳过自身
                if (dependencyName.equals(proto.name)) {
                    continue;
                }

                // 防止重复写入
                if (writtenMessages.contains(dependencyName)) {
                    continue;
                }

                TopFloorMessagesData dependencyMsg = topFloorMessages.stream()
                        .filter(msg -> msg.name.equals(dependencyName))
                        .findFirst()
                        .orElse(null);

                if (dependencyMsg != null) {
                    // 写入依赖message的完整定义
                    for (String line : dependencyMsg.lines) {
                        writer.write(line);
                        writer.newLine();
                    }
                    writer.newLine(); // 添加空行分隔
                    writtenMessages.add(dependencyName);
                }
            }

            boolean isWriteToTopOfMessage = false;
            boolean isWriteToTopOfCmdId = false;

            // 写入目标消息定义
            for (String messageLine : proto.lines) {
                if (proto.cmdId != 0 && isWriteToTopOfMessage && !isWriteToTopOfCmdId) {
                    // 后面要使用的数字 判断是否需要加入 allow_alias 用
                    List<Integer> writeTheNumbers = new ArrayList<>();
                    writeTheNumbers.add(0);
                    writeTheNumbers.add(proto.cmdId);
                    if (!proto.filedMagicNumberMap.isEmpty())
                        writeTheNumbers.add(1);

                    writer.write("\tenum CmdId {\n");
                    if (Tools.hasDuplicates(writeTheNumbers)) {
                        // enum 有重复项
                        writer.write("\t\toption allow_alias = true;\n");
                    }
                    writer.write("\t\tNONE = 0;\n");
                    writer.write("\t\tCMD_ID = " + proto.cmdId + ";\n");
                    if (!proto.filedMagicNumberMap.isEmpty())
                        writer.write("\t\tIS_XOR_VALUE_FIELDS = " + 1 + ";\n");
                    writer.write("\t}");
                    writer.newLine();
                    isWriteToTopOfCmdId = true;
                }
                writer.write(messageLine);
                writer.newLine();
                isWriteToTopOfMessage = true;
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private static void createProtoFileV1(TopFloorMessagesData proto) {
        // 抽样检测
        if (proto.name.equals("UpdateAbilityCreatedMovingPlatformNotify")) {
            log.info("抽样检测:\n{}", proto);
        }

        String fileName = outputProtoDirectory + File.separator + "v1" + File.separator + proto.name + ".proto";

        try (BufferedWriter writer = Files.newBufferedWriter(Paths.get(fileName))) {
            writer.write("// " + Main.PROJECT_ADDRESS + "\n");
            writer.write("// usedTime: " + Main.usedTime + "\n");
            writer.newLine();

            // 写入头部信息
            for (String headerLine : headerLines) {
                writer.write(headerLine);
                writer.newLine();
            }
            // 添加空行分隔
            writer.newLine();

            // 写入需要 import 的 message 定义
            for (String importMessage : proto.needImportMessage) {
                // 防止导入自身
                if (!importMessage.equals(proto.name)) {
                    writer.write("import \"" + importMessage + ".proto\"" + ";");
                    // 确保每个message定义后都有空行分隔
                    writer.newLine();
                }
            }
            // 添加空行分隔
            writer.newLine();

            boolean isWriteToTopOfMessage = false;
            boolean isWriteToTopOfCmdId = false;

            // 写入目标消息定义
            for (String messageLine : proto.lines) {
                if (proto.cmdId != 0 && isWriteToTopOfMessage && !isWriteToTopOfCmdId) {
                    // 后面要使用的数字 判断是否需要加入 allow_alias 用
                    List<Integer> writeTheNumbers = new ArrayList<>();
                    writeTheNumbers.add(0);
                    writeTheNumbers.add(proto.cmdId);
                    if (!proto.filedMagicNumberMap.isEmpty())
                        writeTheNumbers.add(1);

                    writer.write("\tenum CmdId {\n");
                    if (Tools.hasDuplicates(writeTheNumbers)) {
                        // enum 有重复项
                        writer.write("\t\toption allow_alias = true;\n");
                    }
                    writer.write("\t\tNONE = 0;\n");
                    writer.write("\t\tCMD_ID = " + proto.cmdId + ";\n");
                    if (!proto.filedMagicNumberMap.isEmpty())
                        writer.write("\t\tIS_XOR_VALUE_FIELDS = " + 1 + ";\n");
                    writer.write("\t}");
                    writer.newLine();
                    isWriteToTopOfCmdId = true;
                }
                writer.write(messageLine);
                writer.newLine();
                isWriteToTopOfMessage = true;
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }


    /**
     * proto 输出信息数据
     * 这里的数据将写入输出文件
     */
    @ToString
    private static class TopFloorMessagesData {
        String name;                                                                // 输出文件名
        int cmdId = 0;                                                              // CmdId
        List<String> lines = new ArrayList<>();                                     // 自身包含的行
        List<String> needImportMessage = new ArrayList<>();                         // 需要import的message
        List<String> extraNestedMessagesName = new ArrayList<>();                   // 自身额外嵌套类的name
        //        List<topFloorMessagesMetadata> extraNestedMessages = new ArrayList<>();     // 自身额外嵌套类 暂时用不到
        List<FiledMagicNumberMap> filedMagicNumberMap = new ArrayList<>();

        static class FiledMagicNumberMap {
            int filedId;
            String magicNumber1;
            String magicNumber2;
            MagicNumberOperatorMode mode;
        }
    }
}
