# Proto Script JNL
 
一个强大的 Proto 文件处理工具，专为游戏协议文件处理而设计。支持字段替换、文件拆分、配置生成等多种功能。
 
[![zread](https://img.shields.io/badge/Ask_Zread-_.svg?style=for-the-badge&color=00b0aa&labelColor=000000&logo=data%3Aimage%2Fsvg%2Bxml%3Bbase64%2CPHN2ZyB3aWR0aD0iMTYiIGhlaWdodD0iMTYiIHZpZXdCb3g9IjAgMCAxNiAxNiIgZmlsbD0ibm9uZSIgeG1sbnM9Imh0dHA6Ly93d3cudzMub3JnLzIwMDAvc3ZnIj4KPHBhdGggZD0iTTQuOTYxNTYgMS42MDAxSDIuMjQxNTZDMS44ODgxIDEuNjAwMSAxLjYwMTU2IDEuODg2NjQgMS42MDE1NiAyLjI0MDFWNC45NjAxQzEuNjAxNTYgNS4zMTM1NiAxLjg4ODEgNS42MDAxIDIuMjQxNTYgNS42MDAxSDQuOTYxNTZDNS4zMTUwMiA1LjYwMDEgNS42MDE1NiA1LjMxMzU2IDUuNjAxNTYgNC45NjAxVjIuMjQwMUM1LjYwMTU2IDEuODg2NjQgNS4zMTUwMiAxLjYwMDEgNC45NjE1NiAxLjYwMDFaIiBmaWxsPSIjZmZmIi8%2BCjxwYXRoIGQ9Ik00Ljk2MTU2IDEwLjM5OTlIMi4yNDE1NkMxLjg4ODEgMTAuMzk5OSAxLjYwMTU2IDEwLjY4NjQgMS42MDE1NiAxMS4wMzk5VjEzLjc1OTlDMS42MDE1NiAxNC4xMTM0IDEuODg4MSAxNC4zOTk5IDIuMjQxNTYgMTQuMzk5OUg0Ljk2MTU2QzUuMzE1MDIgMTQuMzk5OSA1LjYwMTU2IDE0LjExMzQgNS42MDE1NiAxMy43NTk5VjExLjAzOTlDNS42MDE1NiAxMC42ODY0IDUuMzE1MDIgMTAuMzk5OSA0Ljk2MTU2IDEwLjM5OTlaIiBmaWxsPSIjZmZmIi8%2BCjxwYXRoIGQ9Ik0xMy43NTg0IDEuNjAwMUgxMS4wMzg0QzEwLjY4NSAxLjYwMDEgMTAuMzk4NCAxLjg4NjY0IDEwLjM5ODQgMi4yNDAxVjQuOTYwMUMxMC4zOTg0IDUuMzEzNTYgMTAuNjg1IDUuNjAwMSAxMS4wMzg0IDUuNjAwMUgxMy43NTg0QzE0LjExMTkgNS42MDAxIDE0LjM5ODQgNS4zMTM1NiAxNC4zOTg0IDQuOTYwMVYyLjI0MDFDMTQuMzk4NCAxLjg4NjY0IDE0LjExMTkgMS42MDAxIDEzLjc1ODQgMS42MDAxWiIgZmlsbD0iI2ZmZiIvPgo8cGF0aCBkPSJNNCAxMkwxMiA0TDQgMTJaIiBmaWxsPSIjZmZmIi8%2BCjxwYXRoIGQ9Ik00IDEyTDEyIDQiIHN0cm9rZT0iI2ZmZiIgc3Ryb2tlLXdpZHRoPSIxLjUiIHN0cm9rZS1saW5lY2FwPSJyb3VuZCIvPgo8L3N2Zz4K&logoColor=ffffff)](https://zread.ai/HongchengQ/proto_script_jnl)

## ✨ 特性
 
- 🔤 **智能字段替换** - 基于 Trie 树的高效字符串替换算法，支持批量字段映射
- 📦 **模块化拆分** - 将单体 Proto 文件拆分为独立的模块化文件
- 🎮 **游戏协议支持** - 生成 PacketOpcodes，支持游戏协议处理
- 🚫 **消息黑名单** - 灵活的消息过滤机制
- 🔐 **XOR 字段配置** - 自动生成加密字段配置
- 🔄 **映射还原** - 映射文件的反向还原 -- TODO
 
## 🚀 快速开始
 
### 环境要求
 
- [Java SE Development Kit 25](https://www.oracle.com/java/technologies/downloads/#jdk25-windows)
- [Maven 3.9+](https://maven.apache.org/download.cgi)
 
### 安装与构建
 
```bash
# 克隆项目
git clone https://github.com/HongchengQ/proto_script_jnl.git
cd proto_script_jnl
 
# 构建项目
mvn package
```
 
### 使用方法
 
1. **准备配置文件**
   ```bash
   cp config_example.json config.json
   ```
 
2. **准备输入文件**
   - 将原始 Proto 文件放入 `proto/input/all_in_one.proto`
   - 将映射文件放入 `proto/input/mapping.tsv`
   - （可选）配置消息黑名单 `proto/input/messageBlacklist.json`
 
3. **运行程序**
   ```bash
   java -jar target/proto_script_jnl-pm-jar-with-dependencies.jar
   ```
 
## 📝 配置说明
 
### 基础配置
 
```json
{
  "gameVersion": "2.0.0",           // 游戏版本标记
  "bootMode": 0,                    // 启动模式 TODO
  "inputFilePath": "proto/input/all_in_one.proto",
  "replaceMappingFilePath": "proto/input/mapping.tsv",
  "replaceOutputDirectory": "proto/all_in_one_proto_output",
  "splitOutputDirectory": "proto/dispersible_proto_output",
  "clearOutputFolderForever": true   // 运行前清理输出目录
}
```
 
### 高级配置
 
```json
{
  "packetOpcodesOptional": {
    "createPacketOpcodes": true,
    "opsOutputDirectory": "proto/packet_opcodes_output"
  },
  "generateMessageBlacklistOptional": {
    "enableBlacklist": true,
    "blacklistFilePath": "proto/input/messageBlacklist.json"
  },
  "generateXorFieldConfig": {
    "enableGenerateXorFieldConfig": true,
    "xorOutputDirectory": "proto/xor_field_config_output"
  }
}
```
 
## 📁 输入文件格式
 
### 映射文件 (mapping.tsv)
 
使用制表符分隔的 TSV 格式：
 
```
混淆字段	解混淆字段
IAAEHMCIHOG	This is the replacement text
```
 
### 消息黑名单 (messageBlacklist.json)
 
```json
{
  "message_name": true,   // true: 过滤掉此消息
  "another_message": false, // false: 保留此消息
  "114514": true    // cmdid 也可以
}
```
 

## 🔧 核心功能详解
 
### 字段替换系统
- 使用基于 Trie 树的高效字符串替换算法
- 自动生成替换注释记录
- 支持批量处理大量字段
 
### 文件拆分系统
- 智能分析消息依赖关系
- 自动生成模块化文件结构
- 支持命令 ID 提取和幻数处理
 
### 高级功能
- 自动生成数据包操作码
- 支持消息黑名单过滤
- XOR 字段配置自动生成
 
## 📊 依赖项
 
- **Logback** - 日志框架
- **Jackson** - JSON 处理
- **Apache Commons CSV** - CSV 文件处理
- **Reflections** - 反射库
- **Lombok** - 代码简化
 
## 🤝 贡献
 
欢迎提交 Issue 和 Pull Request！
 
## 📄 许可证
 
本项目采用 [LICENSE](LICENSE) 许可证。
