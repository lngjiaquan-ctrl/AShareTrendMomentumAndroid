# 远程行情 API 合约

Android端不内置AKShare。手机只请求远程HTTPS行情API，因子评分、回测和模拟账户逻辑在手机本地运行。

## 1. 股票列表
`GET https://YOUR_HOST/v1/universe`

响应：
```json
{
  "stocks": [
    {"symbol":"600000","name":"浦发银行","industry":"银行"}
  ]
}
```

## 2. 日线行情
`GET https://YOUR_HOST/v1/bars?symbol=600000&start=20200101&end=20261231`

响应：
```json
{
  "bars": [
    {
      "date":"2026-12-16",
      "open":10.1,
      "high":10.4,
      "low":10.0,
      "close":10.3,
      "adjClose":10.3,
      "volume":123456,
      "amount":123456789,
      "industry":"银行",
      "isSt":false
    }
  ]
}
```

可选认证：请求头 `Authorization: Bearer <TOKEN>`。

## 3. AKShare远程适配
建议在电脑或云服务器运行一个小型FastAPI适配器：
- 服务端使用AKShare获取行情并转换成以上统一字段。
- 手机端不需要Python、AKShare或电脑常驻连接。
- 服务必须使用HTTPS；不要将AKShare接口密钥、云服务器凭据写入APK。
- 不同远程行情供应商只需适配统一JSON格式，Android端不需要修改策略逻辑。

## 4. 数据要求
- `adjClose`：用于技术指标计算的前复权收盘价。
- `open/high/low/close`：原始价格，供模拟撮合近似使用。
- `amount`：成交额，单位人民币元。
- `date`：建议ISO格式 `YYYY-MM-DD`。
- 股票列表最好包含历史退市股票；如果仅提供当前股票列表，历史回测有幸存者偏差。
