# 文文衣橱 R8 规则。依赖库自带 consumer rules（Compose、Room、coroutines），
# 这里只补本项目需要的保留项，不整包 keep，避免裁剪失效。
# 保留源码文件名与行号，崩溃堆栈可读；不保留本地变量表。
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
