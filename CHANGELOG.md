# Changelog

Note the first digit of every adapter version corresponds to the major version of the Chartboost Mediation SDK compatible with that adapter. 
Adapters are compatible with any Chartboost Mediation SDK version within that major version.

All official releases can be found on this repository's [releases page](https://github.com/ChartBoost/chartboost-mediation-android-adapter-bidmachine/releases).

## Table of Contents
- [Mediation 5](#mediation-5)
- [Mediation 4](#mediation-4)

## Mediation 5

### 5.4.0.0.0
- This version of the adapter has been certified with BidMachine Ads SDK 4.0.0.
- Migrate to the BidMachine Ads SDK 4.0.0 API.
- Add `BidMachineAdapterConfiguration.firstPartyData` to pass BidMachine first-party data (user profile, app and publisher facts), which BidMachine Ads SDK 4.0.0 no longer takes globally.
- Remove `BidMachineAdapterConfiguration.targetingParams` and `publisher`, because BidMachine Ads SDK 4.0.0 removed `TargetingParams` and `Publisher`. Use `firstPartyData` instead.
- Pass the GPP string to BidMachine.
- Stop passing the TCF and US Privacy strings to BidMachine. BidMachine Ads SDK 4.0.0 reads them from the default shared preferences itself.

### 5.3.8.0.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.8.0.

### 5.3.7.1.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.7.1.

### 5.3.7.0.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.7.0.

### 5.3.6.1.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.6.1.

### 5.3.6.0.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.6.0.

### 5.3.5.1.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.5.1.

### 5.3.5.0.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.5.0.

### 5.3.4.0.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.4.0.
- Update the `compileSdk` and `targetSdk` to 35.

### 5.3.3.0.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.3.0.

### 5.3.2.1.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.2.1.

### 5.3.2.0.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.2.0.

### 5.3.1.1.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.1.1.

### 5.3.1.0.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.1.0.

### 5.3.0.1.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.0.1.

### 5.3.0.0.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.0.0.
- This version of the adapter supports Chartboost Mediation SDK version 5.+.

## Mediation 4

### 4.3.0.1.0
- This version of the adapter has been certified with BidMachine Ads SDK 3.0.1.

### 4.3.0.0.0
- Uses BidMachine's `getExtrasParam()` method when bidding.
- This version of the adapter has been certified with BidMachine Ads SDK 3.0.0.

### 4.2.7.0.0
- This version of the adapter has been certified with BidMachine Ads SDK 2.7.0.

### 4.2.6.0.0
- This version of the adapter has been certified with BidMachine Ads SDK 2.6.0.

### 4.2.5.2.0
- This version of the adapter has been certified with BidMachine Ads SDK 2.5.2.

### 4.2.5.1.0
- This version of the adapter has been certified with BidMachine Ads SDK 2.5.1.

### 4.2.5.0.0
- This version of the adapter has been certified with BidMachine Ads SDK 2.5.0.

### 4.2.4.2.0
- This version of the adapter has been certified with BidMachine Ads SDK 2.4.2.

### 4.2.4.1.1
- Added price when requesting non-programmatic ads.

### 4.2.4.1.0
- This version of the adapter has been certified with BidMachine Ads SDK 2.4.1.

### 4.2.4.0.1
- Use BidMachine's `canShow` instead of `isLoaded` before displaying ad.

### 4.2.4.0.0
- This version of the adapter has been certified with BidMachine Ads SDK 2.4.0.
