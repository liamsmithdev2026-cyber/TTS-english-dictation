package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object OfflineDictionaryEngine {

    private val scope = CoroutineScope(Dispatchers.IO)

    /**
     * 异步预热并载入离线核心词库
     */
    fun init(context: Context) {
        if (!BuiltinEcDictProvider.isReady()) {
            scope.launch {
                BuiltinEcDictProvider.loadDictionary(context.applicationContext)
            }
        }
    }

    /**
     * 阻塞/挂起直至词库完全就绪 (用于导入 TXT 解析前)
     */
    suspend fun ensureReady(context: Context) {
        if (!BuiltinEcDictProvider.isReady()) {
            BuiltinEcDictProvider.loadDictionary(context.applicationContext)
        }
    }

    /**
     * 毫秒级查词并返回词条 (包含音标、精准中文释义)
     */
    fun lookup(word: String): DictEntry? {
        return BuiltinEcDictProvider.find(word)
    }

    fun isReady(): Boolean = BuiltinEcDictProvider.isReady()
    fun totalWords(): Int = BuiltinEcDictProvider.size()
}
