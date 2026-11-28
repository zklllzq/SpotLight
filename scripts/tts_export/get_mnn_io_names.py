#!/usr/bin/env python3
"""
用 pymnn 读取 MNN 模型的输入/输出名称与顺序（无需 cmake/GetMNNInfo）。
用法: python get_mnn_io_names.py /path/to/model.mnn
"""
import sys

def main():
    if len(sys.argv) < 2:
        print("用法: python get_mnn_io_names.py <model.mnn>")
        sys.exit(1)
    path = sys.argv[1]
    try:
        import MNN.nn as nn
    except ImportError:
        print("需要安装 pymnn: pip install pymnn")
        sys.exit(1)
    m = nn.load_module_from_file(path, [], [])
    if m is None:
        print("加载失败:", path)
        sys.exit(1)
    info = m.get_info()
    inputs = info.get("inputNames", [])
    outputs = info.get("outputNames", [])
    print("输入 (顺序):", inputs)
    print("输出 (顺序):", outputs[:10] if len(outputs) > 10 else outputs)
    if len(outputs) > 10:
        print("  ... 共", len(outputs), "个输出")

if __name__ == "__main__":
    main()
