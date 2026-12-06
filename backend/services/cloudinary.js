const cloudinary = require('cloudinary').v2;

cloudinary.config({
  cloud_name: process.env.CLOUDINARY_CLOUD_NAME,
  api_key: process.env.CLOUDINARY_API_KEY,
  api_secret: process.env.CLOUDINARY_API_SECRET,
});

async function uploadFoodImage(base64DataUri) {
  if (!process.env.CLOUDINARY_CLOUD_NAME) {
    throw new Error('Cloudinary environment variables are not configured');
  }
  const result = await cloudinary.uploader.upload(base64DataUri, {
    folder: 'share-food-share-love/donations',
    transformation: [{ width: 1200, crop: 'limit', quality: 'auto' }],
  });
  return result.secure_url;
}

module.exports = { uploadFoodImage };
