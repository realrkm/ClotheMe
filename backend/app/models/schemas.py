"""Pydantic request and response models for ClotheMe API."""

from datetime import datetime
from enum import Enum
from typing import Dict, List, Optional

from pydantic import BaseModel, Field


class ClothingCategory(str, Enum):
    TSHIRT = "t_shirt"
    SHIRT = "shirt"
    BLOUSE = "blouse"
    TROUSERS = "trousers"
    JEANS = "jeans"
    SHORTS = "shorts"
    SKIRT = "skirt"
    DRESS = "dress"
    JACKET = "jacket"
    COAT = "coat"
    SUIT = "suit"
    SWEATER = "sweater"
    HOODIE = "hoodie"
    SHOES = "shoes"
    ACCESSORIES = "accessories"


class VtonSlot(str, Enum):
    """Canonical layering slot used by the sequential virtual try-on pipeline."""

    LOWER_BODY = "lower_body"
    UPPER_BODY = "upper_body"
    OUTERWEAR = "outerwear"
    FULL_BODY = "full_body"
    FOOTWEAR = "footwear"
    ACCESSORY = "accessory"


CATEGORY_TO_SLOT: Dict[ClothingCategory, VtonSlot] = {
    ClothingCategory.TROUSERS: VtonSlot.LOWER_BODY,
    ClothingCategory.JEANS: VtonSlot.LOWER_BODY,
    ClothingCategory.SHORTS: VtonSlot.LOWER_BODY,
    ClothingCategory.SKIRT: VtonSlot.LOWER_BODY,
    ClothingCategory.TSHIRT: VtonSlot.UPPER_BODY,
    ClothingCategory.SHIRT: VtonSlot.UPPER_BODY,
    ClothingCategory.BLOUSE: VtonSlot.UPPER_BODY,
    ClothingCategory.SWEATER: VtonSlot.UPPER_BODY,
    ClothingCategory.HOODIE: VtonSlot.UPPER_BODY,
    ClothingCategory.JACKET: VtonSlot.OUTERWEAR,
    ClothingCategory.COAT: VtonSlot.OUTERWEAR,
    ClothingCategory.DRESS: VtonSlot.FULL_BODY,
    ClothingCategory.SUIT: VtonSlot.FULL_BODY,
    ClothingCategory.SHOES: VtonSlot.FOOTWEAR,
    ClothingCategory.ACCESSORIES: VtonSlot.ACCESSORY,
}


class CaptureMode(str, Enum):
    FULL_BODY = "full_body"
    UPPER_BODY = "upper_body"


class JobStatus(str, Enum):
    QUEUED = "queued"
    ANALYZING_PHOTO = "analyzing_photo"
    DETECTING_POSE = "detecting_pose"
    PROCESSING_GARMENTS = "processing_garments"
    GENERATING_OUTFIT = "generating_outfit"
    ENHANCING_IMAGE = "enhancing_image"
    COMPLETED = "completed"
    FAILED = "failed"
    CANCELLED = "cancelled"


class BoundingBox(BaseModel):
    x: float = Field(..., ge=0.0, le=1.0, description="Normalized left coordinate")
    y: float = Field(..., ge=0.0, le=1.0, description="Normalized top coordinate")
    width: float = Field(..., gt=0.0, le=1.0, description="Normalized width")
    height: float = Field(..., gt=0.0, le=1.0, description="Normalized height")


class ExtractedGarment(BaseModel):
    garment_id: str
    suggested_name: str
    category: ClothingCategory
    slot: VtonSlot
    confidence: float = Field(..., ge=0.0, le=1.0)
    bounding_box: BoundingBox
    dominant_colors: List[str] = Field(default_factory=list, description="Hex colors like #1E3A5F")
    cutout_png_base64: str = Field(..., description="Transparent PNG encoded as base64")
    width: int
    height: int


class GarmentExtractionResponse(BaseModel):
    extraction_id: str
    extractor_backend: str
    item_count: int
    items: List[ExtractedGarment]
    processing_ms: int


class ProviderStatus(BaseModel):
    name: str
    display_name: str
    configured: bool
    is_default: bool
    supports_multi_pass: bool = True
    supported_slots: List[VtonSlot]
    missing_configuration: List[str] = Field(default_factory=list)
    notes: str = ""


class HealthResponse(BaseModel):
    status: str
    app_name: str
    environment: str
    default_provider: str
    ephemeral_ttl_seconds: int
    providers: List[ProviderStatus]


class GarmentLayerSpec(BaseModel):
    category: ClothingCategory
    description: str = ""


class TryOnStageEvent(BaseModel):
    stage: JobStatus
    message: str
    timestamp: datetime
    current_step: Optional[int] = None
    total_steps: Optional[int] = None


class TryOnJobResponse(BaseModel):
    job_id: str
    status: JobStatus
    provider: str
    capture_mode: CaptureMode
    current_stage_message: str
    completed_passes: int = 0
    total_passes: int = 0
    stages: List[TryOnStageEvent] = Field(default_factory=list)
    warnings: List[str] = Field(default_factory=list)
    result_url: Optional[str] = None
    error_message: Optional[str] = None
    created_at: datetime
    updated_at: datetime
    expires_at: datetime
