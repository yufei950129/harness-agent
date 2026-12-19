# HarnessAgent 沙箱基础镜像
#
# 包含：Python 3.12、Node.js 22（含 npm/npx）、中文字体（Noto CJK + 文泉驿）、
# 常用命令行工具（git/curl/wget/jq/ripgrep/zip 等）、PDF 工具（poppler）、
# LibreOffice（PPTX/DOCX/XLSX -> PDF）、FFmpeg 与 numpy/imageio（视频合成）。
#
# 构建：
#   docker build -t harness-sandbox:latest docker/sandbox
# 使用（application.yml）：
#   harness.sandbox.docker.image: harness-sandbox:latest
#
# 说明：Node 直接从官方镜像拷贝，避免 Debian 源里版本过旧；
# Chromium / 编译器按需在下方「可选扩展」处取消注释。

# ---------- Node.js 来源 ----------
FROM node:22-slim AS node

# ---------- 运行镜像 ----------
FROM python:3.12-slim-bookworm

# 构建时可选切换软件源（默认官方源；国内建议：
#   docker build --build-arg APT_MIRROR=mirrors.aliyun.com \
#                --build-arg PIP_INDEX_URL=https://mirrors.aliyun.com/pypi/simple/ \
#                -t harness-sandbox:latest docker/sandbox）
ARG APT_MIRROR=deb.debian.org
ARG PIP_INDEX_URL=https://pypi.org/simple

ENV DEBIAN_FRONTEND=noninteractive \
    LANG=zh_CN.UTF-8 \
    LC_ALL=zh_CN.UTF-8 \
    TZ=Asia/Shanghai \
    PIP_NO_CACHE_DIR=1 \
    PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1

# 常用命令行工具 + 中文字体
RUN if [ -f /etc/apt/sources.list.d/debian.sources ]; then \
      sed -i "s|deb.debian.org|${APT_MIRROR}|g" /etc/apt/sources.list.d/debian.sources; \
    fi \
 && if [ -f /etc/apt/sources.list ]; then \
      sed -i "s|deb.debian.org|${APT_MIRROR}|g" /etc/apt/sources.list; \
    fi \
 && apt-get update \
 && apt-get install -y --no-install-recommends \
      ca-certificates curl wget git \
      unzip zip xz-utils tar \
      jq ripgrep less procps file \
      poppler-utils \
      fonts-noto-cjk fonts-noto-cjk-extra \
      fonts-wqy-zenhei fonts-wqy-microhei \
      tzdata locales \
 && sed -i 's/^# *\(zh_CN.UTF-8\)/\1/' /etc/locale.gen \
 && locale-gen \
 && update-locale LANG=zh_CN.UTF-8 \
 && ln -snf /usr/share/zoneinfo/$TZ /etc/localtime \
 && echo $TZ > /etc/timezone \
 && rm -rf /var/lib/apt/lists/*

# Node.js 22 + npm（从官方镜像拷贝）
COPY --from=node /usr/local/bin/node /usr/local/bin/node
COPY --from=node /usr/local/lib/node_modules /usr/local/lib/node_modules
RUN ln -sf /usr/local/lib/node_modules/npm/bin/npm-cli.js /usr/local/bin/npm \
 && ln -sf /usr/local/lib/node_modules/npm/bin/npx-cli.js /usr/local/bin/npx \
 && node -v && npm -v

# Python 常用库（文档 / 表格 / PDF / 抓取）
RUN pip install --index-url ${PIP_INDEX_URL} --upgrade pip \
 && pip install --index-url ${PIP_INDEX_URL} \
      openpyxl python-pptx python-docx \
      pypdf pdfplumber reportlab \
      markdown beautifulsoup4 lxml \
      requests pyyaml

# LibreOffice：PPTX / DOCX / XLSX -> PDF
# 用法：soffice --headless --convert-to pdf --outdir /workspace xxx.pptx
RUN apt-get update \
 && apt-get install -y --no-install-recommends \
      libreoffice-impress libreoffice-writer libreoffice-calc \
 && rm -rf /var/lib/apt/lists/*

# FFmpeg：视频/音频合成（独立成层，避免改动影响上方字体与 LibreOffice 缓存）
RUN apt-get update \
 && apt-get install -y --no-install-recommends ffmpeg \
 && rm -rf /var/lib/apt/lists/*

# 视频合成相关 Python 库
RUN pip install --index-url ${PIP_INDEX_URL} numpy imageio imageio_ffmpeg

# ---------- 可选扩展（按需取消注释） ----------
# # 编译工具（安装带原生扩展的 pip/npm 包时需要）
# RUN apt-get update && apt-get install -y --no-install-recommends build-essential \
#  && rm -rf /var/lib/apt/lists/*
# # HTML -> PDF（无需浏览器）
# RUN apt-get update && apt-get install -y --no-install-recommends \
#       libpango-1.0-0 libpangoft2-1.0-0 libharfbuzz0b libffi8 libcairo2 \
#  && pip install weasyprint \
#  && rm -rf /var/lib/apt/lists/*
WORKDIR /workspace
CMD ["bash"]
