package cn.edu.ubaa.plus.api.ibuaa

import io.ktor.client.HttpClient
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * i 北航原生会话的绑定与缓存。
 *
 * 按「账号 + 连接路线」隔离：切换账号或路线后旧会话不再可用，登录取消与退出时整体清空。 会话材料只保存在内存，不写入磁盘，也不输出到日志。
 */
internal class IbuaaBinding(
    private val clientFactory: () -> HttpClient,
    private val credentials: () -> Pair<String, String>?,
    private val clientFactoryForKey: () -> HttpClient = clientFactory,
) {
  private val mutex = Mutex()
  private val sessions = mutableMapOf<String, IbuaaSession>()
  private val failed = mutableSetOf<String>()

  private fun scope(account: String, route: String): String =
      "${account.trim().lowercase()}@${route.lowercase()}"

  /**
   * 取当前作用域的原生会话；必要时用已保存凭据建立一次。
   *
   * 已失败过的作用域不再重复尝试，避免反复用错误凭据冲击上游。
   */
  suspend fun session(account: String, route: String): IbuaaSession? {
    val key = scope(account, route)
    mutex
        .withLock { sessions[key] }
        ?.let {
          return it
        }
    if (mutex.withLock { key in failed }) return null
    val (username, password) = credentials() ?: return null
    val created =
        runCatching { IbuaaClient(clientFactoryForKey()).login(username, password) }.getOrNull()
    return mutex.withLock {
      if (created == null) {
        failed.add(key)
        null
      } else {
        sessions.getOrPut(key) { created }
      }
    }
  }

  /** 登录成功后重置失败标记，允许对新凭据重新尝试。 */
  suspend fun reset() {
    mutex.withLock {
      sessions.clear()
      failed.clear()
    }
  }

  /** 作废指定作用域的会话，例如切换账号或路线时。 */
  suspend fun invalidate(account: String, route: String) {
    val key = scope(account, route)
    mutex.withLock {
      sessions.remove(key)
      failed.remove(key)
    }
  }

  /** 当前已建立的会话数，用于测试与诊断。 */
  suspend fun sessionCount(): Int = mutex.withLock { sessions.size }
}
