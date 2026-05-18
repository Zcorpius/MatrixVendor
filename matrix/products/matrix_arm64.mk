#
# Copyright (C) 2026 The Android Open Source Project
#
# Matrix vendor product configuration for arm64
#

# HAL services
PRODUCT_PACKAGES += \
    android.hardware.vibrator-service.matrix \

# Vendor apps
PRODUCT_PACKAGES += \
    BinderServerApp \
    BinderClientApp \

# Vendor properties
PRODUCT_VENDOR_PROPERTIES += \
    ro.vendor.matrix.version=1.0 \
    ro.vendor.matrix.device=matrix_arm64 \

