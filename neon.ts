import { defineConfig } from "@neon/config/v1";

export default defineConfig({
  auth: false,
  functions: {
    kuttappisync: {
      name: "Kuttappi AI live sync API",
      source: "neon/sync.ts",
      env: {
        KUTTAPPI_SYNC_TOKEN: {
          value: process.env.KUTTAPPI_SYNC_TOKEN,
          required: true,
        },
      },
    },
  },
  branch: (branch) => {
    if (branch.isDefault) {
      return {};
    }
    if (!branch.exists) {
      return { ttl: "7d" };
    }
    return {};
  },
});
