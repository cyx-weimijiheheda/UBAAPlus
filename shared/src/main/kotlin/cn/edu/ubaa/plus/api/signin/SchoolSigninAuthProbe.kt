package cn.edu.ubaa.plus.api.signin

import cn.edu.ubaa.plus.api.ibuaa.IbuaaBinding
import cn.edu.ubaa.plus.api.signin.SchoolSigninAuth.Capability
import cn.edu.ubaa.plus.api.signin.SchoolSigninAuth.MissingCondition
import kotlinx.coroutines.CancellationException

/**
 * 登录后探测课堂授权是否可用。
 *
 * 登录成功时尝试建立 i 北航原生会话：
 * - 建立成功 → [Capability.AVAILABLE]，扫码可走原生提交；
 * - 凭据缺失或握手失败 → [Capability.UNAVAILABLE]，回退官方扫码；
 * - 曾经可用但本次失效 → [Capability.EXPIRED]。
 *
 * 探测失败不影响普通 SSO 登录结果：CAS 会话仍然有效，只是课堂授权不可用。
 */
class SchoolSigninAuthProbe(
    /** 原生会话来源；为 null 表示当前无法建立会话（例如未保存凭据）。 */
    private val binding: IbuaaBinding?,
    private val onUpdate: (Capability, List<MissingCondition>) -> Unit = { capability, missing ->
      SchoolSigninAuth.update(capability, missing)
    },
) {
  /**
   * 探测一次，返回最新能力。
   *
   * 只有用户允许自动登录且凭据齐全时才尝试握手，避免在用户未许可时反复发起认证。
   */
  suspend fun probe(
      account: String,
      route: String,
      allowed: Boolean,
  ): Capability {
    if (!allowed) {
      onUpdate(Capability.UNAVAILABLE, listOf(MissingCondition.NATIVE_SESSION_UNAVAILABLE))
      return Capability.UNAVAILABLE
    }
    val session =
        try {
          binding?.session(account, route)
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (error: Exception) {
          null
        }
    return if (session == null) {
      val capability =
          if (SchoolSigninAuth.probe() == Capability.AVAILABLE) Capability.EXPIRED
          else Capability.UNAVAILABLE
      onUpdate(capability, listOf(MissingCondition.NATIVE_SESSION_UNAVAILABLE))
      capability
    } else {
      onUpdate(Capability.AVAILABLE, emptyList())
      Capability.AVAILABLE
    }
  }

  /**
   * CAS 有效但课堂授权失效时，只重建课堂授权，最多一次。
   *
   * 不修改 CAS 会话，也不回退普通 SSO；失败即返回 false 交回退路径处理。
   */
  suspend fun recoverOnce(account: String, route: String): Boolean {
    if (!SchoolSigninAuth.allowsNativeSubmit() && SchoolSigninAuth.probe() != Capability.EXPIRED) {
      return false
    }
    val active = binding ?: return false
    return runCatching {
          active.invalidate(account, route)
          active.session(account, route) != null
        }
        .onSuccess { recovered ->
          if (recovered) SchoolSigninAuth.update(Capability.AVAILABLE, emptyList())
          else
              SchoolSigninAuth.update(
                  Capability.EXPIRED,
                  listOf(MissingCondition.NATIVE_SESSION_UNAVAILABLE),
              )
        }
        .getOrDefault(false)
  }

  /** 登录取消、退出或切换账号时清理授权结论与缓存会话。 */
  suspend fun clear() {
    SchoolSigninAuth.reset()
    binding?.reset()
  }
}
