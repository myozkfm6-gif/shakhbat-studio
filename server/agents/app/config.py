"""إعدادات خادم الوكلاء. كلها من متغيرات البيئة أو ملف agents.env على السيرفر؛ ماكو مفاتيح بالكود.

المفاتيح السرية تنقرى من ملفات بصلاحية 600 على السيرفر (نفس ملفات البوابة والبوت)، مو من Git:
  api.key     مفتاح التطبيق/البوابة (Bearer) ← نفسه يحمي هذا الخادم
  jarvis.key  مفتاح مزود بندق
  kilo.key    (اختياري) مفتاح حساب Kilo المجاني: يرفع حد الاستخدام
"""
from __future__ import annotations

import os
from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict

HOME = os.environ.get("SHAKHBAT_HOME", "/opt/shakhbat")


class Settings(BaseSettings):
    app_name: str = "Shakhbat Agent Server"
    host: str = "127.0.0.1"
    port: int = 8095
    # ترتيب المزودات: الأول هو العقل المشترك لكل الوكلاء، والباقي احتياط إذا فشل
    agent_providers: str = "bunduq,kilo,local"
    # مزود مخصص متوافق مع OpenAI (من الحزمة الأصلية): إذا انضبط يصير الأول بالترتيب
    openai_api_key: str = ""
    openai_base_url: str = ""
    model_name: str = ""
    # تغيير النموذج بدون تعديل كود: AGENT_MODEL_<PROVIDER>=اسم
    agent_model_bunduq: str = "gpt-6.1-sol"
    agent_model_kilo: str = "nvidia/nemotron-3.5-super-vl:free"
    # مجموعة نماذج Kilo المجانية: الطلبات تتوزع عليها بالتناوب حتى ما يوصل نموذج واحد لحد المعدل،
    # والي يرد 429 أو يتأخر ينركن دقيقة ويروح الطلب فوراً للي بعده (بدل انتظار أو مزود بطيء)
    agent_models_kilo: str = ("nvidia/nemotron-3.5-super-vl:free,kilo-auto/free,"
                              "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free,upstage/solar-mini-4-5-free")
    # نماذج خفيفة سريعة بس ضعيفة بالرسم: ما تستلم شغل الوكلاء الثقيلين (heavy_agents)
    light_models: str = "upstage/solar-mini-4-5-free"
    heavy_agents: str = "drawing,animator,planner,code_engineer"
    kilo_timeout_seconds: int = 45
    cooldown_seconds: int = 60
    agent_model_local: str = "shakhbat"
    max_concurrent_jobs: int = 2          # مهام فريق بنفس الوقت (2 vCPU)
    max_model_concurrency: int = 4        # طلبات نموذج بنفس الوقت (نماذج بعيدة: ما تاكل معالج السيرفر)
    max_queue: int = 20                   # مهام تنتظر بالطابور
    max_agent_steps: int = 12             # حد خطوات الوكلاء بالمهمة الواحدة
    model_timeout_seconds: int = 150
    model_retries: int = 2
    job_timeout_seconds: int = 720
    max_tokens_default: int = 900
    max_tokens_drawing: int = 4000
    rate_limit_per_minute: int = 30       # طلبات API لكل عنوان
    max_body_bytes: int = 256 * 1024
    max_upload_bytes: int = 24 * 1024 * 1024   # رفع صورة/فيديو لأدوات الاستوديو (/v1/media/...)
    api_bearer_token: str = ""            # إذا فارغ: ينقرى من api.key
    data_dir: str = f"{HOME}/agents-data"
    gateway_url: str = "http://127.0.0.1:8090"   # بوابة المعرفة (RAG) الموجودة
    model_config = SettingsConfigDict(env_file=(".env", f"{HOME}/agents.env"), extra="ignore")

    def bearer(self) -> str:
        return self.api_bearer_token or read_secret("api.key")


def read_secret(name: str) -> str:
    try:
        return (Path(HOME) / name).read_text().strip()
    except OSError:
        return os.environ.get(name.replace(".", "_").upper(), "")


settings = Settings()
