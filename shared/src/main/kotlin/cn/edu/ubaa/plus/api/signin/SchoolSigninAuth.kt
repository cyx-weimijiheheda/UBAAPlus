package cn.edu.ubaa.plus.api.signin

/**
 * 课堂扫码签到的学校授权适配器。
 *
 * 学校当前的扫码签到要求一段**委托授权**：由「i 北航」原生会话用企业微信 OAuth 换取一次性 `code`，再用它向 iClass 申请 `taskid/signSecret`，最后对
 * `JYDSIGN+taskid+nonce+stu_scan_sign` 做 HMAC-SHA256 才能提交。UBAAPlus 没有学校为第三方应用登记的客户端身份，也没有可用的委托入口，
 * 因此**不模拟官方客户端、不截取其它应用的回调**，这条链在本项目里保持不可用。
 *
 * 适配器的职责是把这个边界表达清楚，并给上层一个稳定的判断依据： 只有明确拿到学校授权时才允许走原生提交，其余情况一律回退到官方扫码与返程考勤核对。
 *
 * 该实现不读取、不保存、不输出任何凭据、票据或授权码。
 */
object SchoolSigninAuth {
  /** 学校授权能力的状态。 */
  enum class Capability {
    /**
     * 本应用没有学校登记的委托入口，无法取得授权材料。
     *
     * 这是当前的真实状态：iClass 只认「i 北航」原生会话换出的企业微信 OAuth code， 而该会话需要模拟企业微信 Windows 客户端，属于明确不采用的路径。
     */
    UNAVAILABLE,

    /** 已拿到可用授权；原生提交会被放行。当前无来源，保留给将来学校开放委托后接入。 */
    AVAILABLE,

    /** 授权曾经可用但已失效，需要重新走登录流程。 */
    EXPIRED,
  }

  /** 学校授权缺失时，说明具体缺哪一项接入条件。 */
  enum class MissingCondition(val description: String) {
    /** 学校没有为第三方应用登记客户端身份（appid / agentid 属官方应用）。 */
    REGISTERED_CLIENT("学校未为 UBAAPlus 登记企业微信应用身份，无法发起委托授权"),

    /** 学校没有提供面向第三方的 OAuth 委托接口或回调地址。 */
    DELEGATED_CALLBACK("学校未提供第三方可用的授权回调，无法接管 OAuth code"),

    /** 需要的原生会话属于官方客户端协议，本应用不模拟。 */
    NATIVE_CLIENT_PROTOCOL("课堂授权要求「i 北航」原生客户端会话，本项目不模拟官方客户端"),
  }

  /**
   * 探测当前可用的授权能力。
   *
   * 恒返回 [Capability.UNAVAILABLE]：没有学校支持的委托入口时，上层必须走回退路径。 该函数保留为唯一判断入口，将来学校开放委托时只需在这里接入，上层无需改动。
   */
  fun probe(): Capability = Capability.UNAVAILABLE

  /** 当前缺失的接入条件，用于向用户解释为什么只能走官方扫码。 */
  fun missingConditions(): List<MissingCondition> =
      if (probe() == Capability.AVAILABLE) {
        emptyList()
      } else {
        listOf(
            MissingCondition.REGISTERED_CLIENT,
            MissingCondition.DELEGATED_CALLBACK,
            MissingCondition.NATIVE_CLIENT_PROTOCOL,
        )
      }

  /** 是否允许走应用内原生签到提交；只有明确拿到授权才为 true。 */
  fun allowsNativeSubmit(): Boolean = probe() == Capability.AVAILABLE
}
