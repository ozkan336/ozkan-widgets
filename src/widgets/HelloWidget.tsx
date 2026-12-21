'use no memo';
import React from 'react';
import { FlexWidget, TextWidget } from 'react-native-android-widget';

export function HelloWidget() {
  return (
    <FlexWidget
      clickAction="OPEN_APP"
      style={{
        height: 'match_parent',
        width: 'match_parent',
        justifyContent: 'center',
        alignItems: 'center',
        backgroundColor: '#1E293B',
        borderRadius: 16,
      }}
    >
      <TextWidget
        text="Merhaba"
        style={{ fontSize: 28, color: '#FFFFFF', fontWeight: 'bold' }}
      />
    </FlexWidget>
  );
}
