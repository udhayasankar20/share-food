const { Expo } = require('expo-server-sdk');

const expo = new Expo();

/**
 * Dispatch push notifications to registered NGO/volunteer Expo push tokens.
 * In production, look up nearby NgoSubscription documents via $geoWithin / $near.
 */
async function notifyNearbyNgos(donation, pushTokens = []) {
  const validTokens = pushTokens.filter((token) => Expo.isExpoPushToken(token));
  if (validTokens.length === 0) {
    return { sent: 0 };
  }

  const messages = validTokens.map((to) => ({
    to,
    sound: 'default',
    title: `Surplus Food Nearby: ${donation.title}`,
    body: `${donation.servingsCount} ${donation.foodType} servings ready at ${donation.pickupAddress}`,
    data: {
      donationId: String(donation._id),
      foodType: donation.foodType,
    },
  }));

  const chunks = expo.chunkPushNotifications(messages);
  const tickets = [];
  for (const chunk of chunks) {
    const ticketChunk = await expo.sendPushNotificationsAsync(chunk);
    tickets.push(...ticketChunk);
  }
  return { sent: tickets.length, tickets };
}

module.exports = { notifyNearbyNgos };
