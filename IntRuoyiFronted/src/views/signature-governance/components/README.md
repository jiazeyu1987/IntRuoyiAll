# 电子签名链接开发用法

新增电子签名显示统一使用 `SignatureTimeLink` 并传入 `show-signer`。组件输出 `姓名（yyyy-MM-dd HH:mm:ss）`，点击仍打开原电子签名详情。业务事件编号和固定“电子签名”文字不作为链接内容。

```vue
<SignatureTimeLink
  v-if="row.signature"
  show-signer
  :signature-id="row.signature.signatureId"
  :signer="row.signature.signerName"
  :completed-at="row.signature.completedAt"
  :signed-at="row.signature.signedAt"
/>
```

`signer` 传这笔签名的原签名人，`completedAt` 传手选业务时间，`signedAt` 传同一笔记录的签署时间。未选择业务时间时，组件自动使用该笔签署时间。调用方无需自己拼接姓名、格式化时间或补齐时间。不要使用当前用户、当前时间或其他记录的数据。

时间统一按北京时间显示到秒，支持本地日期字符串、带时区字符串、毫秒时间戳和后端日期数组。原始证据详情保留自身时间精度。缺少姓名显示“签名人未记录”，无效时间如实显示，不改用另一笔时间。

已有只显示时间的入口可能在另一列展示姓名。它们继续使用原有属性，不加 `show-signer`，以保留原显示和操作。旧插槽内容也保持原样。新签名入口使用上面的完整示例，无需自定义插槽。

特殊详情需要保留自己的点击操作时，链接文字使用同一个格式函数。

```ts
import { formatSignatureLinkText } from '@/views/signature-governance/components/signatureRecordEvidence'

const text = formatSignatureLinkText(signature.signerName, signature.completedAt, signature.signedAt)
```

开发用例覆盖手选时间优先、未选使用同笔签署时间、秒精度、原签名人缺失、旧时间列及自定义插槽保持原样，以及详情仍分别展示业务时间和签署时间。运行 `node --test tests/unit/signature-time-link-display.test.cjs`，工作目录为 `IntRuoyiFronted`。
