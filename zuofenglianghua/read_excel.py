import pandas as pd
import os

# 获取当前目录
current_dir = os.getcwd()
print(f"当前目录: {current_dir}")

# 列出当前目录下的文件
print("\n当前目录下的文件:")
for file in os.listdir(current_dir):
    if file.endswith('.xlsx'):
        print(f"  - {file}")

# 尝试读取Excel文件
file_path = os.path.join(current_dir, '运行保障室“办实事”问题导向清单（样例）.xlsx')
print(f"\n尝试读取文件: {file_path}")
print(f"文件存在: {os.path.exists(file_path)}")

try:
    df = pd.read_excel(file_path)
    print(f"\n读取成功!")
    print(f"行数: {len(df)}")
    print(f"列数: {len(df.columns)}")
    print("\n表头:")
    print(df.columns.tolist())
    print("\n前5行数据:")
    print(df.head())
except Exception as e:
    print(f"读取失败: {e}")