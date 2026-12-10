package cn.edu.ubaa.plus.api.signin

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 一次扫码签到的尝试票据。
 *
 * 用来防止重复点击、取消后重放、账号或路线切换后继续提交：每次准备授权都会换取一张新票据， 提交时必须持有一张仍然有效、且作用域（账号 + 路线）未变的票据。
 */
class SigninAttemptTicket
internal constructor(
    /** 递增代号，每次准备或作废都会推进。 */
    val generation: Long,
    /** 账号，用于判断切换后票据是否仍然有效。 */
    val account: String,
    /** 连接路线，用于判断切换后票据是否仍然有效。 */
    val route: String,
) {
  internal var consumed: Boolean = false
}

/**
 * 扫码签到的单次提交守卫。
 *
 * 约束：
 * - 同一作用域内只允许一张未消费的票据，避免重复打开扫码导致并发提交；
 * - 提交、取消、账号切换、路线切换都会让旧票据失效；
 * - 消费后不能再次提交，杜绝回执未知时的自动重发。
 */
class SigninAttemptGuard {
  private val mutex = Mutex()
  private var generation = 0L
  private var current: SigninAttemptTicket? = null

  /** 为指定账号与路线开启一次新尝试，使之前未完成的票据全部失效。 */
  suspend fun begin(account: String, route: String): SigninAttemptTicket =
      mutex.withLock {
        generation += 1
        SigninAttemptTicket(generation, account, route).also { current = it }
      }

  /**
   * 判断票据是否仍可用于提交，并在同一个临界区内标记为已消费。
   *
   * @return true 表示可以提交：票据未消费、代号未推进、账号与路线都未变化。
   */
  suspend fun claim(ticket: SigninAttemptTicket): Boolean =
      mutex.withLock {
        val valid = !ticket.consumed && ticket.generation == generation && current === ticket
        if (valid) {
          ticket.consumed = true
          current = null
        }
        valid
      }

  /** 主动作废当前票据；取消扫码、退出登录、切换账号或路线时调用。 */
  suspend fun cancel() {
    mutex.withLock {
      generation += 1
      current?.consumed = true
      current = null
    }
  }

  /** 是否存在尚未完成、也未被消费的尝试；用于防止重复打开扫码。 */
  suspend fun hasPendingAttempt(): Boolean = mutex.withLock { current != null }

  /** 当前作用域；没有进行中的尝试时为 null。 */
  suspend fun currentScope(): Pair<String, String>? =
      mutex.withLock { current?.let { it.account to it.route } }
}
