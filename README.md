# FPR-220

提测源代码：[https://devops03.miaxishz.com/svn/基线源代码/产品开发中心/指纹类/Android/FPR-220 V3.0 MSC](https://devops03.miaxishz.com/svn/基线源代码/产品开发中心/指纹类/Android/FPR-220 V3.0 MSC)

提测包：[https://devops03.miaxishz.com/svn/测试库/产品开发中心/SDK/Android/FPR-220 V3.0 MSC](https://devops03.miaxishz.com/svn/测试库/产品开发中心/SDK/Android/FPR-220 V3.0 MSC)

驱动源代码：[Gitlab](http://192.168.11.218/android/android-sdk/driver/sm-93m_driver/-/tree/dev_93m_92ms)



------

## Demo：V1.0.4｜驱动：V1.2.0

 **2023年03月30**

1. 更新活体算法到V3.0.1.20230328版本；



## Demo：V1.0.3｜驱动：V1.2.0

 **2023年03月29**

1. 更新活体算法；



## Demo：V1.0.2｜驱动：V1.2.0

 **2023年03月22**

1. 修复数据库(DiskTemplates)的删除(remove)功能；
1. TEMPLATE(HOST)不允许输入空格；
1. Open不允许重复打开；
1. 下位机1000个特征的时候搜索时间超时改成10s，防止下位机还在搜索的状态，上位机通信超时报524008错误；



## Demo：V1.0.1｜驱动：V1.1.9

 **2023年03月02**

1. 基础功能模块：指纹照片显示、日志显示、手指检测、采图、Video;
1. 设置模块：活体、NFIQ、波特率设置;
1. 上位机模块：算法选择、注册、比对、搜索、删除、清空、数据库展示;
1. 下位机模块：算法选择、注册、比对、搜索、删除、清空、上传特征、存储容量;
1. 导出模块：不同特征导出、指纹照片导出、FIR导出;
1. 信息模块：指纹NFIQ、指纹特征展示、sdk版本、算法版本、下位机版本、活体算法版本
