require 'json'
package = JSON.parse(File.read(File.join(__dir__, 'package.json')))
Pod::Spec.new do |s|
  s.name = 'UySkaner'
  s.version = package['version']
  s.summary = package['description']
  s.license = package['license']
  s.homepage = 'https://habibsoliha.github.io/habib-til/'
  s.author = package['author']
  s.source = { :git => 'https://github.com/habibsoliha/habib-til.git', :tag => package['version'] }
  s.source_files = 'ios/Sources/**/*.swift'
  s.ios.deployment_target = '13.0'
  s.dependency 'Capacitor'
  s.weak_frameworks = 'RoomPlan'
  s.swift_version = '5.1'
end
