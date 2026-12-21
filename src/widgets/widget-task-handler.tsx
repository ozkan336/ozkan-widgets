import React from 'react';
import type { WidgetTaskHandlerProps } from 'react-native-android-widget';
import { EggWidget } from './EggWidget';
import { HelloWidget } from './HelloWidget';

export async function widgetTaskHandler(props: WidgetTaskHandlerProps) {
  const { widgetName, width, height } = props.widgetInfo;

  switch (props.widgetAction) {
    case 'WIDGET_ADDED':
    case 'WIDGET_UPDATE':
    case 'WIDGET_RESIZED':
      if (widgetName === 'Hello') {
        props.renderWidget(<HelloWidget />);
      } else if (widgetName === 'Egg') {
        props.renderWidget({
          light: <EggWidget width={width} height={height} />,
          dark: <EggWidget width={width} height={height} dark />,
        });
      }
      break;
    default:
      break;
  }
}
