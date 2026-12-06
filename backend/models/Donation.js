const mongoose = require('mongoose');

const FOOD_TYPES = ['VEG', 'NON_VEG', 'MIXED'];
const DONATION_STATUSES = ['AVAILABLE', 'CLAIMED', 'PICKED_UP', 'DELIVERED', 'EXPIRED'];

const donationSchema = new mongoose.Schema(
  {
    donorId: {
      type: String,
      required: [true, 'donorId is required'],
      trim: true,
      index: true,
    },
    title: {
      type: String,
      required: [true, 'title is required'],
      trim: true,
      minlength: 3,
      maxlength: 120,
    },
    description: {
      type: String,
      trim: true,
      maxlength: 600,
      default: '',
    },
    foodType: {
      type: String,
      enum: FOOD_TYPES,
      required: [true, 'foodType is required'],
    },
    servingsCount: {
      type: Number,
      required: [true, 'servingsCount is required'],
      min: [1, 'servingsCount must be at least 1'],
      max: [1000, 'servingsCount cannot exceed 1000'],
    },
    expiresAt: {
      type: Date,
      required: [true, 'expiresAt is required'],
    },
    imageUrl: {
      type: String,
      trim: true,
      default: '',
    },
    pickupAddress: {
      type: String,
      required: [true, 'pickupAddress is required'],
      trim: true,
      maxlength: 250,
    },
    pickupLocation: {
      type: {
        type: String,
        enum: ['Point'],
        required: true,
        default: 'Point',
      },
      // GeoJSON coordinates order: [longitude, latitude]
      coordinates: {
        type: [Number],
        required: [true, 'pickupLocation.coordinates [lng, lat] are required'],
        validate: {
          validator(coords) {
            return (
              Array.isArray(coords) &&
              coords.length === 2 &&
              Number.isFinite(coords[0]) &&
              Number.isFinite(coords[1]) &&
              coords[0] >= -180 &&
              coords[0] <= 180 &&
              coords[1] >= -90 &&
              coords[1] <= 90
            );
          },
          message: 'pickupLocation.coordinates must be valid [longitude, latitude]',
        },
      },
    },
    status: {
      type: String,
      enum: DONATION_STATUSES,
      default: 'AVAILABLE',
      required: true,
    },
    claimedBy: {
      type: String,
      trim: true,
      default: null,
    },
    pickupOtp: {
      type: String,
      match: [/^\d{4}$/, 'pickupOtp must be a 4-digit string'],
      default: null,
    },
    deliveredAt: {
      type: Date,
      default: null,
    },
  },
  {
    timestamps: true,
  }
);

// Geospatial 2dsphere index for $near / $geoWithin queries
donationSchema.index({ pickupLocation: '2dsphere' });

// Compound index for fast active/unexpired listing queries and TTL/expiry sweeps
donationSchema.index({ status: 1, expiresAt: 1 });

module.exports = {
  Donation: mongoose.model('Donation', donationSchema),
  FOOD_TYPES,
  DONATION_STATUSES,
};
