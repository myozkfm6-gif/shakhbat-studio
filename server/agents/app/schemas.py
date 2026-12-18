from typing import Any, Literal

from pydantic import BaseModel, Field, field_validator

TaskType = Literal["auto", "art", "draw", "character", "animation", "story", "production", "code", "research", "environment", "scene", "continue", "episode", "pixel"]
AGENT_IDS = {"planner", "art_director", "drawing", "character_bible", "animator", "storyboard", "background",
             "dialogue", "critic", "researcher", "production", "code_engineer", "qa"}


class RunRequest(BaseModel):
    message: str = Field(min_length=1, max_length=12000)
    language: str = Field(default="العربية العراقية", max_length=40)
    task_type: TaskType = "auto"
    size: int | None = None        # غرفة البكسل: حجم الشبكة
    frames: int | None = None      # غرفة البكسل: عدد الإطارات
    doc: dict | None = None        # غرفة البكسل: المستند الحالي للتعديل (shakhbat.pixel.v1)
    mode: Literal["studio", "animate"] = "studio"
    project_context: dict[str, Any] = Field(default_factory=dict)
    character_bible: dict[str, Any] = Field(default_factory=dict)
    history: list[tuple[str, str]] = Field(default_factory=list, max_length=24)
    knowledge: str = Field(default="", max_length=4000)
    # تعليمات الرسم الحالية من التطبيق (ArtistAgent.systemPrompt)، حتى الرسام يكتب نفس البروتوكول
    drawing_system: str = Field(default="", max_length=20000)
    agents: list[str] = Field(default_factory=list, max_length=21)
    save_character: bool = False
    # ذاكرة المشروع ودليل الأسلوب (اختياريين): الوكلاء يقرون ملخصهم بس
    project_id: str = Field(default="", max_length=64)
    style: str = Field(default="", max_length=64)
    source: Literal["app", "bot", "api", "test"] = "api"

    @field_validator("agents")
    @classmethod
    def known_agents(cls, v):
        bad = [a for a in v if a not in AGENT_IDS]
        if bad:
            raise ValueError(f"وكلاء غير معروفين: {bad}")
        return v

    @field_validator("history")
    @classmethod
    def roles(cls, v):
        return [(r, t[:2000]) for r, t in v if r in ("user", "assistant")]


class AgentStep(BaseModel):
    agent: str
    purpose: str
    output: str


class RunResponse(BaseModel):
    """شكل الرد القديم للحزمة (محفوظ للتوافق) + الحقول الجديدة."""
    request_id: str
    selected_agents: list[str]
    steps: list[AgentStep]
    result: str
    status: str
    kind: str | None = None
    drawing: dict | None = None
    drawing_report: dict | None = None
    detail: dict | None = None


class CharacterIn(BaseModel):
    name: str = Field(min_length=1, max_length=60)
    face: Any = None
    eyes: Any = None
    colors: dict[str, str] = Field(default_factory=dict)
    outfit: Any = None
    proportions: Any = None
    body: Any = None
    parts: list[str] = Field(default_factory=list)
    references: list[str] = Field(default_factory=list)
    note: str = Field(default="", max_length=300)
