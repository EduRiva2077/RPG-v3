// O padrão do Angular, mais um Chrome com WebGL por software: o tabuleiro 3D também é testado sem placa de vídeo.
module.exports = (config) => config.set({
  frameworks: ['jasmine', '@angular-devkit/build-angular'],
  plugins: [
    require('karma-jasmine'), require('karma-chrome-launcher'), require('karma-jasmine-html-reporter'),
    require('karma-coverage'), require('@angular-devkit/build-angular/plugins/karma'),
  ],
  reporters: ['progress', 'kjhtml'],
  browsers: ['Chrome'],
  customLaunchers: {
    ChromeHeadless3d: { base: 'ChromeHeadless', flags: ['--no-sandbox', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] },
  },
  restartOnFileChange: true,
});
