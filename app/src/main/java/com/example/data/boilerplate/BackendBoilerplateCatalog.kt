package com.example.data.boilerplate

data class StackLayerSpec(
    val layer: String,
    val technology: String,
    val details: String
)

object BackendBoilerplateCatalog {
    val stackLayers = listOf(
        StackLayerSpec(
            layer = "Mobile Frontend",
            technology = "React Native + Expo Router / Kotlin Compose",
            details = "GPS discovery (expo-location / FusedLocationProviderClient) and interactive pickup pins."
        ),
        StackLayerSpec(
            layer = "Backend API",
            technology = "Node.js + Express.js",
            details = "REST endpoints for surplus food posting, geospatial ${'$'}near lookup, atomic claims, and OTP handoff."
        ),
        StackLayerSpec(
            layer = "Database & Indexing",
            technology = "MongoDB Atlas + Mongoose",
            details = "2dsphere index on pickupLocation GeoJSON Point + compound index { status: 1, expiresAt: 1 }."
        ),
        StackLayerSpec(
            layer = "Media & NGO Alerts",
            technology = "Cloudinary + Expo Push Notifications",
            details = "Optimized food photo uploads and instant radius push alerts to nearby NGO volunteers."
        )
    )

    val donationSchemaJs = """
const mongoose = require('mongoose');

const donationSchema = new mongoose.Schema({
  donorId: { type: String, required: true, index: true },
  title: { type: String, required: true, trim: true, maxlength: 120 },
  description: { type: String, trim: true, default: '' },
  foodType: { type: String, enum: ['VEG', 'NON_VEG', 'MIXED'], required: true },
  servingsCount: { type: Number, required: true, min: 1 },
  expiresAt: { type: Date, required: true },
  imageUrl: { type: String, default: '' },
  pickupAddress: { type: String, required: true },
  pickupLocation: {
    type: { type: String, enum: ['Point'], required: true, default: 'Point' },
    coordinates: { type: [Number], required: true } // [longitude, latitude]
  },
  status: {
    type: String,
    enum: ['AVAILABLE', 'CLAIMED', 'PICKED_UP', 'DELIVERED', 'EXPIRED'],
    default: 'AVAILABLE'
  },
  claimedBy: { type: String, default: null },
  pickupOtp: { type: String, match: /^\d{4}$/, default: null },
  deliveredAt: { type: Date, default: null }
}, { timestamps: true });

donationSchema.index({ pickupLocation: '2dsphere' });
donationSchema.index({ status: 1, expiresAt: 1 });

module.exports = mongoose.model('Donation', donationSchema);
    """.trimIndent()

    val donationsRoutesJs = """
// POST /api/donations -> create listing + upload photo + notify NGOs
// GET  /api/donations/nearby?lat=...&lng=...&radiusKm=10&foodType=VEG
const query = {
  status: 'AVAILABLE',
  expiresAt: { ${'$'}gt: new Date() },
  pickupLocation: {
    ${'$'}near: {
      ${'$'}geometry: { type: 'Point', coordinates: [lng, lat] },
      ${'$'}maxDistance: radiusKm * 1000
    }
  }
};

// POST /api/donations/:id/claim -> atomic lock via findOneAndUpdate
const claimed = await Donation.findOneAndUpdate(
  { _id: id, status: 'AVAILABLE', expiresAt: { ${'$'}gt: new Date() } },
  { ${'$'}set: { status: 'CLAIMED', claimedBy: volunteerId, pickupOtp } },
  { new: true, runValidators: true }
);

// POST /api/donations/:id/pickup -> idempotent 4-digit OTP check
const pickedUp = await Donation.findOneAndUpdate(
  { _id: id, status: 'CLAIMED', claimedBy: volunteerId, pickupOtp: otp },
  { ${'$'}set: { status: 'PICKED_UP' } },
  { new: true }
);
    """.trimIndent()
}
