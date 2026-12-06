const express = require('express');
const crypto = require('crypto');
const { Donation, FOOD_TYPES } = require('../models/Donation');
const { uploadFoodImage } = require('../services/cloudinary');
const { notifyNearbyNgos } = require('../services/notifications');

const router = express.Router();

function generateFourDigitOtp() {
  return crypto.randomInt(1000, 10000).toString();
}

/**
 * POST /api/donations
 * Create a new surplus food listing, optionally upload photo to Cloudinary,
 * and dispatch Expo Push Notifications to nearby NGOs/volunteers.
 */
router.post('/', async (req, res, next) => {
  try {
    const {
      donorId,
      title,
      description,
      foodType,
      servingsCount,
      expiresAt,
      imageUrl,
      imageBase64,
      pickupAddress,
      longitude,
      latitude,
      pickupLocation,
    } = req.body;

    let resolvedImageUrl = imageUrl || '';
    if (!resolvedImageUrl && imageBase64) {
      resolvedImageUrl = await uploadFoodImage(imageBase64);
    }

    const coordinates = pickupLocation?.coordinates || [
      Number(longitude),
      Number(latitude),
    ];

    const donation = await Donation.create({
      donorId,
      title,
      description,
      foodType,
      servingsCount: Number(servingsCount),
      expiresAt: new Date(expiresAt),
      imageUrl: resolvedImageUrl,
      pickupAddress,
      pickupLocation: {
        type: 'Point',
        coordinates,
      },
      status: 'AVAILABLE',
    });

    // Fire-and-forget nearby NGO push notification broadcast
    notifyNearbyNgos(donation).catch((err) =>
      console.warn('Expo push notification dispatch warning:', err.message)
    );

    return res.status(201).json({
      message: 'Donation listing created',
      donation,
    });
  } catch (err) {
    return next(err);
  }
});

/**
 * GET /api/donations/nearby
 * Query active, unexpired listings within a radius (in km) around lat/lng
 * using MongoDB $near, with optional foodType filtering.
 */
router.get('/nearby', async (req, res, next) => {
  try {
    const lat = Number(req.query.lat);
    const lng = Number(req.query.lng);
    const radiusKm = Math.min(Math.max(Number(req.query.radiusKm) || 10, 0.5), 100);
    const { foodType } = req.query;

    if (!Number.isFinite(lat) || !Number.isFinite(lng)) {
      return res.status(400).json({ error: 'Valid lat and lng query parameters are required' });
    }

    const query = {
      status: 'AVAILABLE',
      expiresAt: { $gt: new Date() },
      pickupLocation: {
        $near: {
          $geometry: {
            type: 'Point',
            coordinates: [lng, lat],
          },
          $maxDistance: radiusKm * 1000,
        },
      },
    };

    if (foodType && FOOD_TYPES.includes(String(foodType).toUpperCase())) {
      query.foodType = String(foodType).toUpperCase();
    }

    const donations = await Donation.find(query).limit(50);

    return res.json({
      count: donations.length,
      radiusKm,
      donations,
    });
  } catch (err) {
    return next(err);
  }
});

/**
 * POST /api/donations/:id/claim
 * Atomically lock an AVAILABLE, unexpired listing via findOneAndUpdate,
 * assign volunteerId, and generate a 4-digit pickupOtp.
 * Idempotent for the same volunteer retrying their own claim request.
 */
router.post('/:id/claim', async (req, res, next) => {
  try {
    const { id } = req.params;
    const { volunteerId } = req.body;

    if (!volunteerId || typeof volunteerId !== 'string') {
      return res.status(400).json({ error: 'volunteerId is required' });
    }

    const now = new Date();
    const pickupOtp = generateFourDigitOtp();

    // Atomic conditional transition: only succeeds if currently AVAILABLE and unexpired
    const claimedDonation = await Donation.findOneAndUpdate(
      {
        _id: id,
        status: 'AVAILABLE',
        expiresAt: { $gt: now },
      },
      {
        $set: {
          status: 'CLAIMED',
          claimedBy: volunteerId,
          pickupOtp,
        },
      },
      {
        new: true,
        runValidators: true,
      }
    );

    if (claimedDonation) {
      return res.json({
        message: 'Donation claimed successfully',
        idempotent: false,
        donation: claimedDonation,
      });
    }

    // Check why the atomic lock did not match (idempotent retry vs race conflict vs expired)
    const existing = await Donation.findById(id);
    if (!existing) {
      return res.status(404).json({ error: 'Donation not found' });
    }

    if (existing.status === 'CLAIMED' && existing.claimedBy === volunteerId) {
      return res.json({
        message: 'Donation already claimed by this volunteer',
        idempotent: true,
        donation: existing,
      });
    }

    if (existing.expiresAt <= now || existing.status === 'EXPIRED') {
      return res.status(410).json({ error: 'Donation has expired' });
    }

    return res.status(409).json({
      error: 'Donation is no longer available (already claimed or picked up)',
      currentStatus: existing.status,
    });
  } catch (err) {
    return next(err);
  }
});

/**
 * POST /api/donations/:id/pickup
 * Verify the 4-digit OTP and atomically transition status from CLAIMED -> PICKED_UP.
 * Idempotent if already PICKED_UP by the same volunteer.
 */
router.post('/:id/pickup', async (req, res, next) => {
  try {
    const { id } = req.params;
    const { volunteerId, otp } = req.body;

    if (!volunteerId || !otp || !/^\d{4}$/.test(String(otp))) {
      return res.status(400).json({ error: 'volunteerId and a 4-digit otp are required' });
    }

    // Atomic conditional update prevents race conditions during concurrent pickup requests
    const pickedUpDonation = await Donation.findOneAndUpdate(
      {
        _id: id,
        status: 'CLAIMED',
        claimedBy: volunteerId,
        pickupOtp: String(otp),
      },
      {
        $set: {
          status: 'PICKED_UP',
        },
      },
      {
        new: true,
        runValidators: true,
      }
    );

    if (pickedUpDonation) {
      return res.json({
        message: 'Pickup verified via OTP',
        idempotent: false,
        donation: pickedUpDonation,
      });
    }

    const existing = await Donation.findById(id);
    if (!existing) {
      return res.status(404).json({ error: 'Donation not found' });
    }

    // Idempotent replay: volunteer already completed OTP verification for this donation
    if (
      (existing.status === 'PICKED_UP' || existing.status === 'DELIVERED') &&
      existing.claimedBy === volunteerId
    ) {
      return res.json({
        message: 'Pickup already verified',
        idempotent: true,
        donation: existing,
      });
    }

    if (existing.claimedBy !== volunteerId) {
      return res.status(403).json({ error: 'Only the assigned volunteer can verify pickup' });
    }

    if (existing.status !== 'CLAIMED') {
      return res.status(409).json({
        error: `Cannot verify pickup from status ${existing.status}`,
      });
    }

    return res.status(400).json({ error: 'Invalid 4-digit pickup OTP' });
  } catch (err) {
    return next(err);
  }
});

module.exports = router;
