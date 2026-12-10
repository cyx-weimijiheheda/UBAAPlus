package cn.edu.ubaa.plus.api.signin

/**
 * 课堂扫码签到的学校授权适配器。
 *
 * 学校当前的扫码签到要求一段委托授权：由「i 北航」原生会话用企业微信 OAuth 换取一次性 `code`，再用它向 iClass 申请 `taskid/signSecret`，最后对
 * `JYDSIGN+taskid+nonce+stu_scan_sign` 做 HMAC-SHA256 才能提交。本项目按学校部署的客户端协议实现了这段握手（见 `api/ibuaa`）。
 *
 * 授权是否可用取决于三个条件同时成立：
 * 1. 能读到学校部署的客户端配置（corp_id 与登录公钥）；
 * 2. 保存的凭据能建立 i 北航原生会话；
 * 3. 原生会话能换出带 code 的 OAuth 回调。 任一条不成立就回退到官方应用扫码，不做猜测性提交。
 *
 * 该实现不读取、不保存、不输出任何凭据、票据或授权码。
 */
object SchoolSigninAuth {
  /** 学校授权能力的状态。 */
  enum class Capability {
    /** 授权链可用，允许原生提交。 */
    AVAILABLE,

    /** 学校没有可用的委托入口，或当前凭据无法建立原生会话。 */
    UNAVAILABLE,

    /** 授权曾经可用但已失效，需要重新走登录流程。 */
    EXPIRED,
  }

  /** 授权不可用时，说明具体缺哪一项接入条件。 */
  enum class MissingCondition(val description: String) {
    /** 学校没有为第三方应用登记客户端身份（appid / agentid 属官方应用）。 */
    REGISTERED_CLIENT("学校未为 UBAAPlus 登记企业微信应用身份，无法发起委托授权"),

    /** 学校没有提供面向第三方的 OAuth 委托接口或回调地址。 */
    DELEGATED_CALLBACK("学校未提供第三方可用的授权回调，无法接管 OAuth code"),

    /** 需要的原生会话属于官方客户端协议，本应用未启用该路径。 */
    NATIVE_CLIENT_PROTOCOL("课堂授权要求「i 北航」原生客户端会话，当前未启用该路径"),

    /** 原生会话不可用：凭据缺失、握手失败或被拒绝。 */
    NATIVE_SESSION_UNAVAILABLE("无法建立 i 北航原生会话，请重新登录后重试"),
  }

  @Volatile private var capability: Capability = Capability.UNAVAILABLE

  @Volatile
  private var lastMissing: List<MissingCondition> =
      listOf(
          MissingCondition.REGISTERED_CLIENT,
          MissingCondition.DELEGATED_CALLBACK,
          MissingCondition.NATIVE_CLIENT_PROTOCOL,
      )

  /** 由登录层在每次都重新探测，结果缓存在这里供界面与协调器读取。 */
  fun update(capability: Capability, missing: List<MissingCondition> = emptyList()) {
    this.capability = capability
    this.lastMissing =
        if (capability == Capability.AVAILABLE) emptyList()
        else missing.ifEmpty { listOf(MissingCondition.NATIVE_SESSION_UNAVAILABLE) }
  }

  /** 探测当前可用的授权能力。 */
  fun probe(): Capability = capability

  /** 当前缺失的接入条件，用于向用户解释为什么只能走官方扫码。 */
  fun missingConditions(): List<MissingCondition> =
      if (capability == Capability.AVAILABLE) emptyList() else lastMissing

  /** 是否允许走应用内原生签到提交；只有明确拿到授权才为 true。 */
  fun allowsNativeSubmit(): Boolean = capability == Capability.AVAILABLE

  /** 登录取消、退出或切换账号时重置，避免沿用上一个账号的授权结论。 */
  fun reset() {
    capability = Capability.UNAVAILABLE
    lastMissing =
        listOf(
            MissingCondition.REGISTERED_CLIENT,
            MissingCondition.DELEGATED_CALLBACK,
            MissingCondition.NATIVE_CLIENT_PROTOCOL,
        )
  }
}
