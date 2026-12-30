# OnlyOffice 宋体列宽修正

适用于已核对的 Document Server 9.4.0-129。退换货申请单的 D21:M22 合并区固定 72 磅，使用空格对齐多个选项。Windows 96 DPI 下宋体 11 磅的数字宽度为 8 像素，原引擎取 7 像素，导致列宽偏窄、换行后上下裁切。仅当默认字体为宋体或 SimSun、字号为 11、测量值为 7 时调整为 8。其他同条件工作簿也会受影响，升级后须重新核对引擎版本和分页。

## 容器重建后

先确认本机 Docker 上下文及 intruoyi-onlyoffice 归属，使用已获授权的 SimSun，确保在线和转换字体索引均已生成。仓库不包含字体、业务原件或 OnlyOffice 完整引擎。以下命令在 int_qms 根目录用 PowerShell 执行，apply 和 restore 会重启转换服务，安排在无转换任务时执行。

~~~powershell
Get-Content -Raw scripts/runtime/onlyoffice-simsun.py | docker exec -i intruoyi-onlyoffice python3 - apply
Get-Content -Raw scripts/runtime/onlyoffice-simsun.py | docker exec -i intruoyi-onlyoffice python3 - check
~~~

脚本校验原版和修正后的文件摘要，备份位于容器 /var/lib/onlyoffice/qms-simsun-7aa62。需要回滚时执行下列命令，保留宋体安装。

~~~powershell
Get-Content -Raw scripts/runtime/onlyoffice-simsun.py | docker exec -i intruoyi-onlyoffice python3 - restore
~~~

## Playwright 页面回归

本机 8061 前端、48061 后端。用测试管理员登录并在页面核对“12月测试”。进入文控中心的文件上传，选择 QMS 文件、QMS文件夹、QMS / QMS策划 / QMS受控上传，确认文件类型，选择任务提供的 E/1 退换货申请单 XLS。等待提交前预览，点击放大预览，检查第 21 至 22 行，再按 Esc 返回。无需提交审批。

本次实测通过。放大预览显示 A 至 M 列，Quality Control Review 在一行，名单四行，市场部和无均完整，Logistics Company 未拆行。窄侧栏视口不能同时容纳全部列。验收范围为上传页的在线预览，既有归档 PDF 不随引擎更新而改变。
