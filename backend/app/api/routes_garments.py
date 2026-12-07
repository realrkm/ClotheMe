"""Multi-garment detection, extraction, background removal, and classification endpoints."""

from fastapi import APIRouter, File, HTTPException, Query, Request, UploadFile

from app.models.schemas import GarmentExtractionResponse

router = APIRouter(prefix="/api/v1/garments", tags=["Garment Extraction"])


@router.post("/extract", response_model=GarmentExtractionResponse)
async def extract_garments(
    request: Request,
    image: UploadFile = File(..., description="Clothing photograph (single item, outfit, or flat-lay)"),
    max_items: int = Query(default=8, ge=1, le=12),
) -> GarmentExtractionResponse:
    raw = await image.read()
    extractor = request.app.state.garment_extractor
    try:
        return extractor.extract(raw, max_items=max_items)
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
